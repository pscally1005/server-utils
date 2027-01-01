package com.scally.serverutils;

import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * Eagerly loads every plugin class at enable time.
 *
 * <p>The deploy workflow uploads a freshly built jar over the running server's
 * {@code plugins/} directory (open a PR, then reboot to load it). Replacing a running
 * plugin's jar corrupts lazy class loading: classes that were already loaded keep working,
 * but the first time the JVM needs a class it has not loaded yet, it can fail with
 * {@link NoClassDefFoundError} because the jar on disk no longer matches the one the
 * classloader opened. That is exactly what happened on 2027-01-01, when {@code /points}
 * first instantiated {@code MonthlyResult} at the first month rollover, after the PR #51
 * merge deploy had hot-swapped the jar.
 *
 * <p>Loading every {@code com.scally.serverutils} class up front means lazy loading never
 * has to reach into a hot-swapped jar for a class that existed at boot. Classes are loaded
 * but <em>not</em> initialized ({@code Class.forName(name, false, loader)}), so static
 * initializers still run on first real use, exactly as they would without preloading.
 *
 * <p>This does not make hot-swapping reload code: already-loaded classes keep running the
 * old version until the server reboots, and a brand-new class added by a swapped-in jar
 * still cannot load before that reboot. It only stops the upload from breaking the
 * currently running server in the meantime.
 */
public final class ClassPreloader {

    /** Jar-entry prefix for this plugin's own classes. */
    static final String PACKAGE_ENTRY_PREFIX = "com/scally/serverutils/";

    private ClassPreloader() {
    }

    /**
     * Pure filter: given jar entry names, returns the binary class names of this plugin's
     * own classes (including inner and anonymous classes), de-duplicated, in entry order.
     * Non-class entries, classes outside the plugin package, and {@code module-info} are
     * skipped.
     */
    static @NotNull List<String> classNamesFromEntryNames(@NotNull Iterable<String> entryNames) {
        final Set<String> classNames = new LinkedHashSet<>();
        for (final String entryName : entryNames) {
            if (entryName == null
                    || !entryName.startsWith(PACKAGE_ENTRY_PREFIX)
                    || !entryName.endsWith(".class")) {
                continue;
            }
            final String className = entryName
                    .substring(0, entryName.length() - ".class".length())
                    .replace('/', '.');
            if (className.endsWith(".module-info") || className.equals("module-info")) {
                continue;
            }
            classNames.add(className);
        }
        return new ArrayList<>(classNames);
    }

    /**
     * Loads (without initializing) each named class, reporting failures to {@code onFailure}
     * and continuing past them. Returns how many classes loaded successfully.
     */
    static int preload(@NotNull Iterable<String> classNames,
                       @NotNull ClassLoader classLoader,
                       @NotNull Consumer<String> onFailure) {
        int loaded = 0;
        for (final String className : classNames) {
            try {
                Class.forName(className, false, classLoader);
                loaded++;
            } catch (Throwable t) {
                // NoClassDefFoundError, ClassNotFoundException, linkage errors, etc.
                // One bad class must not stop the rest (or plugin enable).
                onFailure.accept("Failed to preload class " + className + ": " + t);
            }
        }
        return loaded;
    }

    /**
     * Preloads every plugin class found in {@code jarFile}. Never throws: an unreadable jar
     * is reported to {@code onFailure} and yields 0.
     *
     * @return how many classes loaded successfully
     */
    public static int preloadFromJar(@NotNull File jarFile,
                                     @NotNull ClassLoader classLoader,
                                     @NotNull Consumer<String> onFailure) {
        final List<String> entryNames = new ArrayList<>();
        try (JarFile jar = new JarFile(jarFile)) {
            final var entries = jar.entries();
            while (entries.hasMoreElements()) {
                final JarEntry entry = entries.nextElement();
                if (!entry.isDirectory()) {
                    entryNames.add(entry.getName());
                }
            }
        } catch (IOException e) {
            onFailure.accept("Could not read plugin jar " + jarFile + " to preload classes: " + e.getMessage());
            return 0;
        }
        return preload(classNamesFromEntryNames(entryNames), classLoader, onFailure);
    }
}
