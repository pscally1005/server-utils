package com.scally.serverutils.activity;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * Listens for player activity and awards activity points.
 *
 * <ul>
 *   <li>{@link PlayerCommandPreprocessEvent} — fires whenever a player runs <em>any</em> command,
 *       including native Minecraft commands and WorldEdit commands, not just commands defined by this
 *       library. Awards 1 point per command.
 *   <li>{@link BlockPlaceEvent} — fires whenever a player places a block. Awards 1 point per block
 *       placed.
 *   <li>{@link EntityPlaceEvent} — fires whenever a player places an entity (armor stand, boat,
 *       minecart, ...). Awards 2 points per entity placed, all entity types.
 *   <li>{@link HangingPlaceEvent} — fires whenever a player places a hanging entity (item frame,
 *       painting). Awards 2 points per hanging entity placed, all types.
 *   <li>{@link PlayerInteractEntityEvent} — fires whenever a player right-clicks an entity
 *       (rotating/inserting into an item frame, equipping an armor stand, opening the Armor Poser
 *       GUI, ...). Awards 2 points per click, all entity types. Its subclasses
 *       {@code PlayerInteractAtEntityEvent} and {@code PlayerArmorStandManipulateEvent} are received
 *       by this same handler; {@link EntityManipulationDeduper} collapses the multiple events one
 *       physical click can fire in a tick into a single award.
 * </ul>
 *
 * <p>Entity work earns points because interior detailing (item frames, armor stands) is entity
 * work, not block placement: without these sources it earned nothing while exterior block
 * placement earned a point per block. Entity actions are worth 2 points
 * (Steven, Jan 1, 2027) to weight detailing work more heavily per action,
 * since it is lower-volume and higher time-per-action than block placement.
 * There is no cooldown or anti-spam filter beyond the
 * same-tick dedupe — the system runs on the honor system, bounded by the daily cap.
 *
 * <p>Players can earn a maximum of {@link ActivityPointsData#DAILY_CAP} points per calendar day
 * (server time, America/Chicago). Points are persisted through {@link ActivityPointsStore}.
 */
public class ActivityPointsListener implements Listener {

    private static final ZoneId SERVER_TIMEZONE = ZoneId.of("America/Chicago");

    private static final int POINTS_PER_COMMAND = 1;
    private static final int POINTS_PER_BLOCK_PLACED = 1;
    private static final int POINTS_PER_ENTITY_PLACED = 2;
    private static final int POINTS_PER_ENTITY_MANIPULATED = 2;

    private final ActivityPointsStore store;
    private final Clock clock;
    private final IntSupplier currentTick;
    private final EntityManipulationDeduper manipulationDeduper = new EntityManipulationDeduper();

    public ActivityPointsListener(ActivityPointsStore store) {
        this(store, Clock.system(SERVER_TIMEZONE));
    }

    /* package-private */ ActivityPointsListener(ActivityPointsStore store, Clock clock) {
        this(store, clock, Bukkit::getCurrentTick);
    }

    /* package-private */ ActivityPointsListener(ActivityPointsStore store, Clock clock,
                                                 IntSupplier currentTick) {
        this.store = store;
        this.clock = clock;
        this.currentTick = currentTick;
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

    // MONITOR + ignoreCancelled: only count placements that actually happen.
    // A cancelled placement puts no entity in the world, so it earns nothing,
    // and MONITOR observes the event after every other plugin has had its say.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        final Player player = event.getPlayer();
        awardPoints(player.getUniqueId(), player.getName(), POINTS_PER_ENTITY_PLACED,
                "placed entity: " + event.getEntity().getType().name());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        final Player player = event.getPlayer();
        awardPoints(player.getUniqueId(), player.getName(), POINTS_PER_ENTITY_PLACED,
                "placed hanging entity: " + event.getEntity().getType().name());
    }

    // Deliberately NOT ignoreCancelled: a cancelled interact can still be real
    // detailing work. In particular, the Armor Poser plugin cancels
    // PlayerInteractAtEntityEvent at HIGHEST when a sneak-right-click opens its
    // posing GUI; counting that click is intentional, as the GUI-open point is
    // the accepted proxy for posing work (the in-GUI edits themselves are
    // plugin messages, not Bukkit events, and earn nothing). MONITOR so the
    // handler sees every report of the click, cancelled or not, and the
    // deduper collapses them to one point.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        final Player player = event.getPlayer();
        final boolean firstReport = manipulationDeduper.tryAcquire(
                player.getUniqueId(),
                event.getRightClicked().getUniqueId(),
                event.getHand(),
                currentTick.getAsInt());
        if (!firstReport) {
            return;
        }
        awardPoints(player.getUniqueId(), player.getName(), POINTS_PER_ENTITY_MANIPULATED,
                "manipulated entity: " + event.getRightClicked().getType().name());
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