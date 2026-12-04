package com.scally.serverutils.loginstreak;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Persists per-player login streak data under the plugin data folder in {@code login-streaks.yml}.
 *
 * <p>Modeled on the existing {@link com.scally.serverutils.distribution.SavedDistributionStore}.
 * Data is kept in an in-memory cache and flushed to disk on every mutation (and again on plugin
 * shutdown) so that streaks survive server restarts.
 */
public final class LoginStreakStore {

    private static final String FILE_NAME = "login-streaks.yml";
    private static final String PLAYERS_PATH = "players";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final File yamlFile;
    private final Map<UUID, LoginStreakData> byPlayer = new HashMap<>();

    public LoginStreakStore(@NotNull File dataFolder) {
        this.yamlFile = new File(dataFolder, FILE_NAME);
    }

    public void load() {
        byPlayer.clear();
        if (!yamlFile.exists()) {
            return;
        }
        final YamlConfiguration yaml = YamlConfiguration.loadConfiguration(yamlFile);
        final ConfigurationSection players = yaml.getConfigurationSection(PLAYERS_PATH);
        if (players == null) {
            return;
        }
        for (String uuidStr : players.getKeys(false)) {
            final UUID uuid;
            try {
                uuid = UUID.fromString(uuidStr);
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            final ConfigurationSection playerSection = players.getConfigurationSection(uuidStr);
            if (playerSection == null) {
                continue;
            }
            final int streakDays = playerSection.getInt("streak-days", 0);
            final String dateStr = playerSection.getString("last-login-date");
            final LocalDate lastLoginDate = dateStr != null ? LocalDate.parse(dateStr, DATE_FORMATTER) : null;
            byPlayer.put(uuid, new LoginStreakData(uuid, streakDays, lastLoginDate));
        }
    }

    public void save() throws IOException {
        final YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, LoginStreakData> e : byPlayer.entrySet()) {
            final String base = PLAYERS_PATH + "." + e.getKey();
            final LoginStreakData data = e.getValue();
            yaml.set(base + ".streak-days", data.getStreakDays());
            if (data.getLastLoginDate() != null) {
                yaml.set(base + ".last-login-date", data.getLastLoginDate().format(DATE_FORMATTER));
            }
        }
        final File parent = yamlFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create data folder: " + parent);
        }
        yaml.save(yamlFile);
    }

    public @Nullable LoginStreakData get(@NotNull UUID owner) {
        return byPlayer.get(owner);
    }

    public @NotNull Map<UUID, LoginStreakData> getAll() {
        return Map.copyOf(byPlayer);
    }

    public void putOrUpdate(@NotNull UUID owner, @NotNull LoginStreakData data) {
        byPlayer.put(owner, data);
    }
}
