package com.scally.serverutils.activity;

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
 * Persists per-player activity points under the plugin data folder in {@code activity-points.yml}.
 *
 * <p>Modeled on the existing {@link com.scally.serverutils.loginstreak.LoginStreakStore}. Data is
 * kept in an in-memory cache and flushed to disk on every mutation (and again on plugin shutdown) so
 * that points survive server restarts.
 */
public final class ActivityPointsStore {

    private static final String FILE_NAME = "activity-points.yml";
    private static final String PLAYERS_PATH = "players";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final File yamlFile;
    private final Map<UUID, ActivityPointsData> byPlayer = new HashMap<>();

    public ActivityPointsStore(@NotNull File dataFolder) {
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
            final int totalPoints = playerSection.getInt("total-points", 0);
            final int pointsToday = playerSection.getInt("points-today", 0);
            final String dateStr = playerSection.getString("points-date");
            final LocalDate pointsDate = dateStr != null ? LocalDate.parse(dateStr, DATE_FORMATTER) : null;
            byPlayer.put(uuid, new ActivityPointsData(uuid, totalPoints, pointsToday, pointsDate));
        }
    }

    public void save() throws IOException {
        final YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, ActivityPointsData> e : byPlayer.entrySet()) {
            final String base = PLAYERS_PATH + "." + e.getKey();
            final ActivityPointsData data = e.getValue();
            yaml.set(base + ".total-points", data.getTotalPoints());
            yaml.set(base + ".points-today", data.getPointsToday());
            if (data.getPointsDate() != null) {
                yaml.set(base + ".points-date", data.getPointsDate().format(DATE_FORMATTER));
            }
        }
        final File parent = yamlFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create data folder: " + parent);
        }
        yaml.save(yamlFile);
    }

    public @Nullable ActivityPointsData get(@NotNull UUID owner) {
        return byPlayer.get(owner);
    }

    public @NotNull Map<UUID, ActivityPointsData> getAll() {
        return Map.copyOf(byPlayer);
    }

    public void putOrUpdate(@NotNull UUID owner, @NotNull ActivityPointsData data) {
        byPlayer.put(owner, data);
    }
}