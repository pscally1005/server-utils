package com.scally.serverutils.activity;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Listens for player activity and awards activity points.
 *
 * <ul>
 *   <li>{@link PlayerCommandPreprocessEvent} — fires whenever a player runs <em>any</em> command,
 *       including native Minecraft commands and WorldEdit commands, not just commands defined by this
 *       library. Awards 1 point per command.
 *   <li>{@link BlockPlaceEvent} — fires whenever a player places a block. Awards 1 point per block
 *       placed.
 * </ul>
 *
 * <p>Players can earn a maximum of {@link ActivityPointsData#DAILY_CAP} points per calendar day
 * (server time, America/Chicago). Points are persisted through {@link ActivityPointsStore}.
 */
public class ActivityPointsListener implements Listener {

    private static final ZoneId SERVER_TIMEZONE = ZoneId.of("America/Chicago");

    private static final int POINTS_PER_COMMAND = 1;
    private static final int POINTS_PER_BLOCK_PLACED = 1;

    private final ActivityPointsStore store;
    private final Clock clock;

    public ActivityPointsListener(ActivityPointsStore store) {
        this(store, Clock.system(SERVER_TIMEZONE));
    }

    /* package-private */ ActivityPointsListener(ActivityPointsStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @EventHandler
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        final Player player = event.getPlayer();
        final UUID uuid = player.getUniqueId();
        final String command = event.getMessage();

        awardPoints(uuid, player.getName(), POINTS_PER_COMMAND,
                "ran command: " + command);
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        final Player player = event.getPlayer();
        final UUID uuid = player.getUniqueId();

        awardPoints(uuid, player.getName(), POINTS_PER_BLOCK_PLACED,
                "placed block: " + event.getBlockPlaced().getType().name());
    }

    private void awardPoints(UUID uuid, String playerName, int points, String reason) {
        final LocalDate today = LocalDate.now(clock);
        // Lazy monthly rollover: close out the previous month before awarding into the new one.
        store.rolloverIfNeeded(YearMonth.from(today));
        final ActivityPointsData existing = store.get(uuid);
        final ActivityPointsData data;
        if (existing == null) {
            data = new ActivityPointsData(uuid, 0, 0, today);
        } else {
            data = existing;
        }

        final int awarded = data.awardPoints(points, today);
        store.putOrUpdate(uuid, data);
        try {
            store.save();
        } catch (IOException e) {
            Bukkit.getLogger().warning("Failed to persist activity points for " + playerName
                    + " (" + reason + "): " + e.getMessage());
        }
    }
}