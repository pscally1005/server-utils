package com.scally.serverutils.activity;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ActivityPointsListenerTest {

    @TempDir
    Path tempDir;

    private static final ZoneId CT = ZoneId.of("America/Chicago");
    private static final UUID STEVE_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    void commandRun_awardsOnePoint() throws Exception {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        final ActivityPointsListener listener = new ActivityPointsListener(store,
                Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), CT));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        final PlayerCommandPreprocessEvent event = mock(PlayerCommandPreprocessEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getMessage()).thenReturn("/say hello");

        listener.onPlayerCommand(event);

        final ActivityPointsData data = store.get(STEVE_UUID);
        assertEquals(1, data.getMonthlyPoints());
        assertEquals(1, data.getPointsToday());
    }

    @Test
    void multipleCommands_accumulatePoints() throws Exception {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        final ActivityPointsListener listener = new ActivityPointsListener(store,
                Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), CT));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        final PlayerCommandPreprocessEvent event1 = mock(PlayerCommandPreprocessEvent.class);
        when(event1.getPlayer()).thenReturn(player);
        when(event1.getMessage()).thenReturn("/say hello");

        final PlayerCommandPreprocessEvent event2 = mock(PlayerCommandPreprocessEvent.class);
        when(event2.getPlayer()).thenReturn(player);
        when(event2.getMessage()).thenReturn("/time set day");

        listener.onPlayerCommand(event1);
        listener.onPlayerCommand(event2);

        final ActivityPointsData data = store.get(STEVE_UUID);
        assertEquals(2, data.getMonthlyPoints());
        assertEquals(2, data.getPointsToday());
    }

    @Test
    void blockPlaced_awardsOnePoint() throws Exception {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        final ActivityPointsListener listener = new ActivityPointsListener(store,
                Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), CT));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        final Block block = mock(Block.class);
        when(block.getType()).thenReturn(org.bukkit.Material.STONE);

        final BlockPlaceEvent event = mock(BlockPlaceEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlockPlaced()).thenReturn(block);

        listener.onBlockPlace(event);

        final ActivityPointsData data = store.get(STEVE_UUID);
        assertEquals(1, data.getMonthlyPoints());
        assertEquals(1, data.getPointsToday());
    }

    @Test
    void dailyCap_limitsPointsTo1000() throws Exception {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        final ActivityPointsListener listener = new ActivityPointsListener(store,
                Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), CT));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        // Award 1500 points worth of commands (capped at 1000 per day)
        for (int i = 0; i < 1500; i++) {
            final PlayerCommandPreprocessEvent event = mock(PlayerCommandPreprocessEvent.class);
            when(event.getPlayer()).thenReturn(player);
            when(event.getMessage()).thenReturn("/say hello " + i);
            listener.onPlayerCommand(event);
        }

        final ActivityPointsData data = store.get(STEVE_UUID);
        assertEquals(ActivityPointsData.DAILY_CAP, data.getPointsToday());
        assertEquals(ActivityPointsData.DAILY_CAP, data.getMonthlyPoints());
    }

    @Test
    void newDay_resetsDailyCounter() throws Exception {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        // Day 1: award 1000 points (cap reached)
        final ActivityPointsListener listener1 = new ActivityPointsListener(store,
                Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), CT));
        for (int i = 0; i < 1000; i++) {
            final PlayerCommandPreprocessEvent event = mock(PlayerCommandPreprocessEvent.class);
            when(event.getPlayer()).thenReturn(player);
            when(event.getMessage()).thenReturn("/say hello " + i);
            listener1.onPlayerCommand(event);
        }
        assertEquals(ActivityPointsData.DAILY_CAP, store.get(STEVE_UUID).getPointsToday());

        // Day 2: counter resets, can earn more
        final ActivityPointsListener listener2 = new ActivityPointsListener(store,
                Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), CT));
        final PlayerCommandPreprocessEvent event = mock(PlayerCommandPreprocessEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getMessage()).thenReturn("/say hello");
        listener2.onPlayerCommand(event);

        final ActivityPointsData data = store.get(STEVE_UUID);
        assertEquals(ActivityPointsData.DAILY_CAP + 1, data.getMonthlyPoints());
        assertEquals(1, data.getPointsToday());
        assertEquals(LocalDate.of(2026, 11, 30), data.getPointsDate());
    }
}