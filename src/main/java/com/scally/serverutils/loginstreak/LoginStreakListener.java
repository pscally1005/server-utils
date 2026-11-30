package com.scally.serverutils.loginstreak;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Listens for player logins and updates each player's consecutive-day login streak, sending a
 * welcome message that shows the current streak.
 *
 * <p>All date math uses the server's CT calendar date ({@code America/Chicago}). A streak increments
 * on consecutive calendar days, stays the same when a player logs in more than once in a day, and
 * resets to 1 after a gap.
 */
public class LoginStreakListener implements Listener {

    private static final ZoneId SERVER_TIMEZONE = ZoneId.of("America/Chicago");

    private final LoginStreakStore store;
    private final Clock clock;

    public LoginStreakListener(LoginStreakStore store) {
        this(store, Clock.system(SERVER_TIMEZONE));
    }

    /* package-private */ LoginStreakListener(LoginStreakStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        final Player player = event.getPlayer();
        final UUID uuid = player.getUniqueId();
        final String name = player.getName();
        final LocalDate today = LocalDate.now(clock);

        final LoginStreakData existing = store.get(uuid);
        final LoginStreakData data;
        if (existing == null) {
            data = new LoginStreakData(uuid, 1, today);
        } else {
            data = existing;
            final LocalDate last = data.getLastLoginDate();
            final int streak;
            if (last == null) {
                streak = 1;
            } else if (last.equals(today)) {
                streak = data.getStreakDays();
            } else if (last.equals(today.minusDays(1))) {
                streak = data.getStreakDays() + 1;
            } else {
                streak = 1;
            }
            data.setStreakDays(streak);
            data.setLastLoginDate(today);
        }

        store.putOrUpdate(uuid, data);
        try {
            store.save();
        } catch (IOException e) {
            Bukkit.getLogger().warning("Failed to persist login streak for " + name + ": " + e.getMessage());
        }

        player.sendMessage("Welcome, " + name + "! You are now on a " + data.getStreakDays() + " day streak!");
    }
}
