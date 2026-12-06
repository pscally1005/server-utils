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
 * <p>Entries are ordered descending by total points.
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

        int rank = 1;
        for (ActivityPointsData data : leaderboard) {
            final String name = playerName(data.getPlayerUuid());
            sender.sendMessage(ChatColor.WHITE + String.valueOf(rank) + ". "
                    + ChatColor.YELLOW + name + ChatColor.WHITE + " — "
                    + data.getTotalPoints() + " points");
            rank++;
        }
        return true;
    }

    private static String playerName(UUID uuid) {
        final String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : uuid.toString();
    }
}