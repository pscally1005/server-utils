package com.scally.serverutils.activity;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Displays a leaderboard of the top activity points on the server via the {@code /points} command.
 *
 * <p>Entries are ordered descending by total points. Every entry behind the leader also shows
 * how many points it trails first place by, in parentheses (e.g. {@code (-100)}), like the
 * games-behind column in baseball standings. The deficit is always measured against first
 * place, not against the entry above.
 */
public class ActivityPointsCommandExecutor implements CommandExecutor {

    private final ActivityPointsStore store;

    public ActivityPointsCommandExecutor(ActivityPointsStore store) {
        this.store = store;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String alias, @NotNull String[] args) {
        final Map<UUID, ActivityPointsData> all = store.getAll();

        final List<ActivityPointsData> leaderboard = all.values().stream()
                .sorted((a, b) -> Integer.compare(b.getTotalPoints(), a.getTotalPoints()))
                .collect(Collectors.toCollection(ArrayList::new));

        sender.sendMessage(ChatColor.GOLD + "=== Top Points ===");
        if (leaderboard.isEmpty()) {
            sender.sendMessage(ChatColor.RED + "No points recorded yet.");
            return true;
        }

        final int leaderPoints = leaderboard.get(0).getTotalPoints();
        int rank = 1;
        for (ActivityPointsData data : leaderboard) {
            final String name = playerName(data.getPlayerUuid());
            final StringBuilder line = new StringBuilder()
                    .append(ChatColor.WHITE).append(rank).append(". ")
                    .append(ChatColor.YELLOW).append(name)
                    .append(ChatColor.WHITE).append(" — ")
                    .append(data.getTotalPoints()).append(" points");
            final int behind = leaderPoints - data.getTotalPoints();
            if (behind > 0) {
                line.append(ChatColor.GRAY).append(" (-").append(behind).append(')');
            }
            sender.sendMessage(line.toString());
            rank++;
        }
        return true;
    }

    private static String playerName(UUID uuid) {
        final String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : uuid.toString();
    }
}