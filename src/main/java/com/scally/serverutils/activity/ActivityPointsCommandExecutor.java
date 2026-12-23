package com.scally.serverutils.activity;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Displays the activity points leaderboards via the {@code /points} command.
 *
 * <p>Two sections, separated by a divider: first, who has won the most months; then the current
 * month's standings. Every known player appears in both sections, including players on zero.
 * Ties share a rank (standard competition ranking: 1, 1, 3) and are ordered alphabetically.
 * Current-month entries behind the leader also show how many points they trail first place by,
 * in parentheses (e.g. {@code (-100)}), like the games-behind column in baseball standings.
 *
 * <p>Running the command first performs the lazy monthly rollover, so the standings shown are
 * always for the current calendar month even if nobody has earned points yet this month.
 */
public class ActivityPointsCommandExecutor implements CommandExecutor {

    private static final ZoneId SERVER_TIMEZONE = ZoneId.of("America/Chicago");
    private static final DateTimeFormatter MONTH_FORMATTER =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

    private final ActivityPointsStore store;
    private final Clock clock;

    public ActivityPointsCommandExecutor(ActivityPointsStore store) {
        this(store, Clock.system(SERVER_TIMEZONE));
    }

    /* package-private */ ActivityPointsCommandExecutor(ActivityPointsStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String alias, @NotNull String[] args) {
        if (store.rolloverIfNeeded(YearMonth.now(clock))) {
            try {
                store.save();
            } catch (IOException e) {
                Bukkit.getLogger().warning("Failed to persist activity points rollover: "
                        + e.getMessage());
            }
        }

        final Map<UUID, ActivityPointsData> all = store.getAll();
        if (all.isEmpty()) {
            sender.sendMessage(ChatColor.GOLD + "=== Months Won ===");
            sender.sendMessage(ChatColor.RED + "No points recorded yet.");
            return true;
        }

        // Section 1: months won (everyone, including zero wins).
        final Map<UUID, Integer> monthsWon = store.getMonthsWon();
        final List<UUID> byMonthsWon = new ArrayList<>(all.keySet());
        byMonthsWon.sort(Comparator
                .comparingInt((UUID uuid) -> monthsWon.getOrDefault(uuid, 0)).reversed()
                .thenComparing(ActivityPointsCommandExecutor::playerName));

        sender.sendMessage(ChatColor.GOLD + "=== Months Won ===");
        int rank = 1;
        int previousWins = -1;
        for (int i = 0; i < byMonthsWon.size(); i++) {
            final UUID uuid = byMonthsWon.get(i);
            final int wins = monthsWon.getOrDefault(uuid, 0);
            if (wins != previousWins) {
                rank = i + 1;
                previousWins = wins;
            }
            sender.sendMessage(ChatColor.WHITE + "" + rank + ". "
                    + ChatColor.YELLOW + playerName(uuid)
                    + ChatColor.WHITE + " — " + wins + (wins == 1 ? " month" : " months"));
        }

        sender.sendMessage(ChatColor.GRAY + "-------------------");

        // Section 2: current month standings with games-behind deficit.
        final YearMonth period = store.getCurrentPeriod();
        final String monthLabel = period != null ? period.format(MONTH_FORMATTER) : "This Month";
        sender.sendMessage(ChatColor.GOLD + "=== " + monthLabel + " ===");

        final List<ActivityPointsData> leaderboard = new ArrayList<>(all.values());
        leaderboard.sort(Comparator
                .comparingInt(ActivityPointsData::getMonthlyPoints).reversed()
                .thenComparing(data -> playerName(data.getPlayerUuid())));

        final int leaderPoints = leaderboard.get(0).getMonthlyPoints();
        rank = 1;
        int previousPoints = -1;
        for (int i = 0; i < leaderboard.size(); i++) {
            final ActivityPointsData data = leaderboard.get(i);
            if (data.getMonthlyPoints() != previousPoints) {
                rank = i + 1;
                previousPoints = data.getMonthlyPoints();
            }
            final StringBuilder line = new StringBuilder()
                    .append(ChatColor.WHITE).append(rank).append(". ")
                    .append(ChatColor.YELLOW).append(playerName(data.getPlayerUuid()))
                    .append(ChatColor.WHITE).append(" — ")
                    .append(data.getMonthlyPoints()).append(" points");
            final int behind = leaderPoints - data.getMonthlyPoints();
            if (behind > 0) {
                line.append(ChatColor.GRAY).append(" (-").append(behind).append(')');
            }
            sender.sendMessage(line.toString());
        }
        return true;
    }

    private static String playerName(UUID uuid) {
        final String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : uuid.toString();
    }
}
