package com.scally.serverutils.loginstreak;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Displays a leaderboard of the top login streaks on the server.
 *
 * <p>Only players with a non-zero, currently active streak are included — that is,
 * {@link LoginStreakData#getStreakDays()} is greater than zero and {@link
 * LoginStreakData#getLastLoginDate()} is today's or yesterday's server date (CT). Entries are
 * ordered descending by streak length.
 */
public class StreaksCommandExecutor implements CommandExecutor {

    private static final ZoneId SERVER_TIMEZONE = ZoneId.of("America/Chicago");

    private final LoginStreakStore store;

    public StreaksCommandExecutor(LoginStreakStore store) {
        this.store = store;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String alias, @NotNull String[] args) {
        final LocalDate today = LocalDate.now(SERVER_TIMEZONE);
        final LocalDate yesterday = today.minusDays(1);

        final List<LoginStreakData> leaderboard = store.getAll().values().stream()
                .filter(data -> data.getStreakDays() > 0)
                .filter(data -> data.getLastLoginDate() != null
                        && (data.getLastLoginDate().equals(today)
                            || data.getLastLoginDate().equals(yesterday)))
                .sorted((a, b) -> Integer.compare(b.getStreakDays(), a.getStreakDays()))
                .collect(Collectors.toCollection(ArrayList::new));

        sender.sendMessage(ChatColor.GOLD + "=== Top Streaks ===");
        if (leaderboard.isEmpty()) {
            sender.sendMessage(ChatColor.RED + "No active streaks right now.");
            return true;
        }

        int rank = 1;
        for (LoginStreakData data : leaderboard) {
            final String name = playerName(data.getPlayerUuid());
            sender.sendMessage(ChatColor.WHITE + String.valueOf(rank) + ". " + ChatColor.YELLOW + name
                    + ChatColor.WHITE + " — " + data.getStreakDays() + " day streak");
            rank++;
        }
        return true;
    }

    private static String playerName(UUID uuid) {
        final String name = Bukkit.getOfflinePlayer(uuid).getName();
        return name != null ? name : uuid.toString();
    }
}
