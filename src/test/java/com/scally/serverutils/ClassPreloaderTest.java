package com.scally.serverutils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClassPreloaderTest {

    @TempDir
    Path tempDir;

    // --- classNamesFromEntryNames: the pure filter ---

    @Test
    void filter_keepsPluginClassesAsBinaryNames() {
        assertEquals(
                List.of("com.scally.serverutils.ServerUtils",
                        "com.scally.serverutils.activity.MonthlyResult"),
                ClassPreloader.classNamesFromEntryNames(List.of(
                        "com/scally/serverutils/ServerUtils.class",
                        "com/scally/serverutils/activity/MonthlyResult.class")));
    }

    @Test
    void filter_keepsInnerAndAnonymousClasses() {
        assertEquals(
                List.of("com.scally.serverutils.Outer$Inner",
                        "com.scally.serverutils.Outer$1"),
                ClassPreloader.classNamesFromEntryNames(List.of(
                        "com/scally/serverutils/Outer$Inner.class",
                        "com/scally/serverutils/Outer$1.class")));
    }

    @Test
    void filter_skipsNonClassEntries() {
        assertEquals(
                List.of("com.scally.serverutils.ServerUtils"),
                ClassPreloader.classNamesFromEntryNames(List.of(
                        "plugin.yml",
                        "com/scally/serverutils/config.yml",
                        "com/scally/serverutils/",
                        "META-INF/MANIFEST.MF",
                        "com/scally/serverutils/ServerUtils.class")));
    }

    @Test
    void filter_skipsClassesOutsidePluginPackage() {
        assertEquals(
                List.of("com.scally.serverutils.ServerUtils"),
                ClassPreloader.classNamesFromEntryNames(List.of(
                        "org/bukkit/plugin/java/JavaPlugin.class",
                        "com/scally/other/Thing.class",
                        // Prefix must match a whole package segment, not just a string prefix.
                        "com/scally/serverutils2/Thing.class",
                        "com/scally/serverutils/ServerUtils.class")));
    }

    @Test
    void filter_skipsModuleInfo() {
        assertEquals(
                List.of("com.scally.serverutils.ServerUtils"),
                ClassPreloader.classNamesFromEntryNames(List.of(
                        "module-info.class",
                        "com/scally/serverutils/module-info.class",
                        "com/scally/serverutils/ServerUtils.class")));
    }

    @Test
    void filter_deduplicatesAndPreservesOrder() {
        assertEquals(
                List.of("com.scally.serverutils.B", "com.scally.serverutils.A"),
                ClassPreloader.classNamesFromEntryNames(List.of(
                        "com/scally/serverutils/B.class",
                        "com/scally/serverutils/A.class",
                        "com/scally/serverutils/B.class")));
    }

    @Test
    void filter_emptyInputYieldsEmpty() {
        assertTrue(ClassPreloader.classNamesFromEntryNames(List.of()).isEmpty());
    }

    // --- preload: loading behavior ---

    @Test
    void preload_loadsRealClassesAndCountsThem() {
        final List<String> failures = new ArrayList<>();
        final int loaded = ClassPreloader.preload(
                List.of("com.scally.serverutils.ClassPreloader",
                        "com.scally.serverutils.activity.MonthlyResult"),
                getClass().getClassLoader(),
                failures::add);
        assertEquals(2, loaded);
        assertTrue(failures.isEmpty(), () -> "unexpected failures: " + failures);
    }

    @Test
    void preload_reportsFailureAndContinuesPastIt() {
        final List<String> failures = new ArrayList<>();
        final int loaded = ClassPreloader.preload(
                List.of("com.scally.serverutils.DoesNotExist",
                        "com.scally.serverutils.ClassPreloader"),
                getClass().getClassLoader(),
                failures::add);
        assertEquals(1, loaded);
        assertEquals(1, failures.size());
        assertTrue(failures.get(0).contains("com.scally.serverutils.DoesNotExist"));
    }

    @Test
    void preload_emptyInputLoadsNothing() {
        assertEquals(0, ClassPreloader.preload(
                List.of(), getClass().getClassLoader(), message -> { }));
    }

    // --- preloadFromJar: jar walking ---

    private File writeJar(String name, List<String> entryNames) throws IOException {
        final Path jarPath = tempDir.resolve(name);
        try (OutputStream out = Files.newOutputStream(jarPath);
             JarOutputStream jar = new JarOutputStream(out)) {
            for (final String entryName : entryNames) {
                jar.putNextEntry(new JarEntry(entryName));
                jar.write(new byte[]{0}); // contents don't matter for entry-name tests
                jar.closeEntry();
            }
        }
        return jarPath.toFile();
    }

    @Test
    void preloadFromJar_missingJarReportsAndReturnsZero() {
        final List<String> failures = new ArrayList<>();
        final int loaded = ClassPreloader.preloadFromJar(
                tempDir.resolve("nope.jar").toFile(),
                getClass().getClassLoader(),
                failures::add);
        assertEquals(0, loaded);
        assertEquals(1, failures.size());
    }

    @Test
    void preloadFromJar_garbageClassEntryFailsGracefully() throws IOException {
        // A .class entry whose bytes are not a real class: loading fails, is reported,
        // and does not throw or stop other entries from being attempted.
        final File jar = writeJar("garbage.jar", List.of(
                "com/scally/serverutils/NotARealClass.class",
                "plugin.yml"));
        final List<String> failures = new ArrayList<>();
        final int loaded = ClassPreloader.preloadFromJar(
                jar, getClass().getClassLoader(), failures::add);
        assertEquals(0, loaded);
        assertEquals(1, failures.size());
        assertTrue(failures.get(0).contains("NotARealClass"));
    }

    @Test
    void preloadFromJar_jarWithNoPluginClassesLoadsNothing() throws IOException {
        final File jar = writeJar("empty.jar", List.of("plugin.yml", "org/example/Thing.class"));
        final List<String> failures = new ArrayList<>();
        assertEquals(0, ClassPreloader.preloadFromJar(
                jar, getClass().getClassLoader(), failures::add));
        assertTrue(failures.isEmpty());
    }
}
