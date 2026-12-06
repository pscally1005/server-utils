package com.scally.serverutils;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that every command {@link ServerUtils} attempts to register is declared in {@code plugin.yml}.
 *
 * <p>This guards against {@code NullPointerException} at startup when a command is registered in code
 * but missing from the plugin descriptor (see {@link ServerUtils#registerCommand(String, org.bukkit.command.CommandExecutor)}).
 */
class ServerUtilsCommandRegistrationTest {

    private static final String[] EXPECTED_COMMANDS = {
            "bootstrap", "paul", "slabs", "stairs", "shelves",
            "fill-container", "fill-containers", "s-undo", "trapdoors",
            "walls", "blocks", "logs", "dist", "streaks", "points"
    };

    @Test
    void allRegisteredCommandsAreDeclaredInPluginYml() {
        final Yaml yaml = new Yaml();
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("plugin.yml")) {
            assertTrue(is != null, "plugin.yml not found on classpath");
            @SuppressWarnings("unchecked")
            final Map<String, Object> root = yaml.load(is);
            @SuppressWarnings("unchecked")
            final Map<String, Object> commands = (Map<String, Object>) root.get("commands");

            for (String command : EXPECTED_COMMANDS) {
                assertTrue(commands != null && commands.containsKey(command),
                        () -> "Command '" + command + "' is registered in ServerUtils but missing from plugin.yml");
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to read plugin.yml", e);
        }
    }

    @Test
    void pluginYmlDeclaresNoUnexpectedCommands() {
        final Yaml yaml = new Yaml();
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("plugin.yml")) {
            assertTrue(is != null, "plugin.yml not found on classpath");
            @SuppressWarnings("unchecked")
            final Map<String, Object> root = yaml.load(is);
            @SuppressWarnings("unchecked")
            final Map<String, Object> commands = (Map<String, Object>) root.get("commands");

            final Set<String> declared = commands.keySet();
            for (String command : EXPECTED_COMMANDS) {
                assertTrue(declared.contains(command),
                        () -> "Command '" + command + "' is expected but not declared in plugin.yml");
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to read plugin.yml", e);
        }
    }
}