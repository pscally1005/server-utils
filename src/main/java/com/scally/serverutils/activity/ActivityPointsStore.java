package com.scally.serverutils.activity;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Persists per-player activity points under the plugin data folder in {@code activity-points.yml}.
 *
 * <p>Points run in monthly periods: everyone starts each month at zero, and when a month ends
 * the player(s) with the most points win it. Rollover is lazy — there is no scheduler; instead
 * {@link #rolloverIfNeeded(YearMonth)} is called whenever points are awarded, {@code /points}
 * is run, and on plugin enable, and closes out the stored period if the calendar has moved past
 * it. That way a server that is offline over a month boundary (or several) still rolls over
 * correctly on next activity; months with no recorded period are simply skipped.
 *
 * <p>Closed months are kept in a history log (winners, winning score, and a full standings
 * snapshot) in the same file. The months-won leaderboard is derived from that log rather than
 * stored as a separate counter.
 *
 * <p>Data is kept in an in-memory cache and flushed to disk on every mutation (and again on
 * plugin shutdown) so that points survive server restarts.
 */
public final class ActivityPointsStore {

    private static final String FILE_NAME = "activity-points.yml";
    private static final String PLAYERS_PATH = "players";
    private static final String CURRENT_PERIOD_PATH = "current-period";
    private static final String HISTORY_PATH = "history";
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final File yamlFile;
    private final Map<UUID, ActivityPointsData> byPlayer = new HashMap<>();
    private final Map<YearMonth, MonthlyResult> history = new TreeMap<>();
    private YearMonth currentPeriod;

    public ActivityPointsStore(@NotNull File dataFolder) {
        this.yamlFile = new File(dataFolder, FILE_NAME);
    }

    public void load() {
        byPlayer.clear();
        history.clear();
        currentPeriod = null;
        if (!yamlFile.exists()) {
            return;
        }
        final YamlConfiguration yaml = YamlConfiguration.loadConfiguration(yamlFile);

        final String periodStr = yaml.getString(CURRENT_PERIOD_PATH);
        if (periodStr != null) {
            currentPeriod = YearMonth.parse(periodStr);
        }

        final ConfigurationSection players = yaml.getConfigurationSection(PLAYERS_PATH);
        if (players != null) {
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
                // Migration: files written before monthly periods stored a lifetime total under
                // "total-points"; those points count toward the current month.
                final int monthlyPoints = playerSection.contains("monthly-points")
                        ? playerSection.getInt("monthly-points", 0)
                        : playerSection.getInt("total-points", 0);
                final int pointsToday = playerSection.getInt("points-today", 0);
                final String dateStr = playerSection.getString("points-date");
                final LocalDate pointsDate = dateStr != null ? LocalDate.parse(dateStr, DATE_FORMATTER) : null;
                byPlayer.put(uuid, new ActivityPointsData(uuid, monthlyPoints, pointsToday, pointsDate));
            }
        }

        final ConfigurationSection historySection = yaml.getConfigurationSection(HISTORY_PATH);
        if (historySection != null) {
            for (String periodKey : historySection.getKeys(false)) {
                final YearMonth period;
                try {
                    period = YearMonth.parse(periodKey);
                } catch (RuntimeException ignored) {
                    continue;
                }
                final ConfigurationSection resultSection = historySection.getConfigurationSection(periodKey);
                if (resultSection == null) {
                    continue;
                }
                final List<UUID> winners = new ArrayList<>();
                for (String winnerStr : resultSection.getStringList("winners")) {
                    try {
                        winners.add(UUID.fromString(winnerStr));
                    } catch (IllegalArgumentException ignored) {
                        // Skip malformed entries rather than failing the whole load.
                    }
                }
                final Map<UUID, Integer> standings = new HashMap<>();
                final ConfigurationSection standingsSection = resultSection.getConfigurationSection("standings");
                if (standingsSection != null) {
                    for (String uuidStr : standingsSection.getKeys(false)) {
                        try {
                            standings.put(UUID.fromString(uuidStr), standingsSection.getInt(uuidStr, 0));
                        } catch (IllegalArgumentException ignored) {
                            // Skip malformed entries rather than failing the whole load.
                        }
                    }
                }
                history.put(period, new MonthlyResult(
                        winners, resultSection.getInt("winning-points", 0), standings));
            }
        }
    }

    public void save() throws IOException {
        final YamlConfiguration yaml = new YamlConfiguration();
        if (currentPeriod != null) {
            yaml.set(CURRENT_PERIOD_PATH, currentPeriod.toString());
        }
        for (Map.Entry<UUID, ActivityPointsData> e : byPlayer.entrySet()) {
            final String base = PLAYERS_PATH + "." + e.getKey();
            final ActivityPointsData data = e.getValue();
            yaml.set(base + ".monthly-points", data.getMonthlyPoints());
            yaml.set(base + ".points-today", data.getPointsToday());
            if (data.getPointsDate() != null) {
                yaml.set(base + ".points-date", data.getPointsDate().format(DATE_FORMATTER));
            }
        }
        for (Map.Entry<YearMonth, MonthlyResult> e : history.entrySet()) {
            final String base = HISTORY_PATH + "." + e.getKey();
            final MonthlyResult result = e.getValue();
            final List<String> winnerStrs = new ArrayList<>();
            for (UUID winner : result.winners()) {
                winnerStrs.add(winner.toString());
            }
            yaml.set(base + ".winners", winnerStrs);
            yaml.set(base + ".winning-points", result.winningPoints());
            for (Map.Entry<UUID, Integer> standing : result.standings().entrySet()) {
                yaml.set(base + ".standings." + standing.getKey(), standing.getValue());
            }
        }
        final File parent = yamlFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create data folder: " + parent);
        }
        yaml.save(yamlFile);
    }

    /**
     * Closes out the stored period if {@code now} is a later month: records the winner(s) and a
     * standings snapshot in the history, resets everyone's monthly points to zero, and starts
     * the new period. A month where nobody scored has no winner. Does nothing if the stored
     * period is already {@code now} (or, defensively, in the future).
     *
     * <p>If no period is stored yet (fresh install, or a pre-monthly data file being migrated),
     * the period is inferred from the most recent points date, falling back to {@code now}, so
     * existing points are credited to the month they were earned in. That inferred period is
     * then closed immediately if the calendar has already moved past it.
     *
     * @return true if a rollover happened and the caller should persist via {@link #save()}
     */
    public boolean rolloverIfNeeded(@NotNull YearMonth now) {
        if (currentPeriod == null) {
            currentPeriod = byPlayer.values().stream()
                    .map(ActivityPointsData::getPointsDate)
                    .filter(date -> date != null)
                    .map(YearMonth::from)
                    .max(Comparator.naturalOrder())
                    .orElse(now);
        }
        if (!now.isAfter(currentPeriod)) {
            return false;
        }

        final Map<UUID, Integer> standings = new HashMap<>();
        int winningPoints = 0;
        for (ActivityPointsData data : byPlayer.values()) {
            standings.put(data.getPlayerUuid(), data.getMonthlyPoints());
            winningPoints = Math.max(winningPoints, data.getMonthlyPoints());
        }
        final List<UUID> winners = new ArrayList<>();
        if (winningPoints > 0) {
            for (Map.Entry<UUID, Integer> standing : standings.entrySet()) {
                if (standing.getValue() == winningPoints) {
                    winners.add(standing.getKey());
                }
            }
        }
        history.put(currentPeriod, new MonthlyResult(winners, winningPoints, standings));

        for (ActivityPointsData data : byPlayer.values()) {
            data.resetMonthlyPoints();
        }
        currentPeriod = now;
        return true;
    }

    /** The month currently being played, or null before the first rollover check. */
    public @Nullable YearMonth getCurrentPeriod() {
        return currentPeriod;
    }

    /** Closed months and their results, oldest first. */
    public @NotNull Map<YearMonth, MonthlyResult> getHistory() {
        return Map.copyOf(history);
    }

    /** How many closed months each player has won, derived from the history log. */
    public @NotNull Map<UUID, Integer> getMonthsWon() {
        final Map<UUID, Integer> monthsWon = new HashMap<>();
        for (MonthlyResult result : history.values()) {
            for (UUID winner : result.winners()) {
                monthsWon.merge(winner, 1, Integer::sum);
            }
        }
        return monthsWon;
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
