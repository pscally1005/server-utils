package com.scally.serverutils.activity;

import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Collapses duplicate reports of a single entity-manipulation click into one.
 *
 * <p>One physical right-click on an entity can fire several Bukkit events in
 * the same tick ({@code PlayerInteractAtEntityEvent},
 * {@code PlayerInteractEntityEvent}, and for armor stands
 * {@code PlayerArmorStandManipulateEvent} — the latter two being subclasses
 * of the first's parent, {@code PlayerInteractEntityEvent}). Without dedupe,
 * one click would award multiple points merely because Bukkit reported it
 * multiple ways.
 *
 * <p>This is deliberately <em>not</em> a cooldown or anti-spam filter: clicks
 * in later ticks always count, however fast they come. The points system runs
 * on the honor system, bounded only by the daily cap.
 *
 * <p>Only the current tick's keys are retained; entries from earlier ticks are
 * dropped as soon as a newer tick is seen, so the set stays bounded by the
 * number of distinct clicks in a single tick.
 */
final class EntityManipulationDeduper {

    private record ClickKey(@NotNull UUID player, @NotNull UUID entity,
                            @Nullable EquipmentSlot hand, int tick) {
    }

    private final Set<ClickKey> seen = new HashSet<>();
    private int latestTick = Integer.MIN_VALUE;

    /**
     * Records a manipulation click.
     *
     * @return {@code true} if this is the first report of this
     * player + entity + hand combination in this tick (award a point);
     * {@code false} if it is a duplicate report of the same click (skip).
     */
    synchronized boolean tryAcquire(@NotNull UUID player, @NotNull UUID entity,
                                    @Nullable EquipmentSlot hand, int tick) {
        if (tick > latestTick) {
            latestTick = tick;
            seen.removeIf(key -> key.tick() < tick);
        }
        return seen.add(new ClickKey(player, entity, hand, tick));
    }

    /** Number of retained keys; visible for tests. */
    synchronized int size() {
        return seen.size();
    }
}
