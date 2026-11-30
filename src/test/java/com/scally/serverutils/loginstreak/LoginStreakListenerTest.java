package com.scally.serverutils.loginstreak;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import net.kyori.adventure.text.Component;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoginStreakListenerTest {

    @TempDir
    Path tempDir;

    private static final ZoneId CT = ZoneId.of("America/Chicago");
    private static final UUID STEVE_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Test
    void firstLogin_streakIsOne() throws Exception {
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        // 2026-11-29 12:00 UTC = 2026-11-29 06:00 CST
        final LoginStreakListener listener = new LoginStreakListener(store,
                Clock.fixed(Instant.parse("2026-11-29T12:00:00Z"), CT));
        listener.onPlayerJoin(new PlayerJoinEvent(player, (Component) null));

        final LoginStreakData data = store.get(STEVE_UUID);
        assertEquals(1, data.getStreakDays());
        assertEquals(LocalDate.of(2026, 11, 29), data.getLastLoginDate());
        verify(player).sendMessage("Welcome, Steve! You are now on a 1 day streak!");
    }

    @Test
    void sameDayLogin_streakUnchanged() throws Exception {
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        store.putOrUpdate(STEVE_UUID, new LoginStreakData(STEVE_UUID, 1, LocalDate.of(2026, 11, 29)));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        final LoginStreakListener listener = new LoginStreakListener(store,
                Clock.fixed(Instant.parse("2026-11-29T15:00:00Z"), CT));
        listener.onPlayerJoin(new PlayerJoinEvent(player, (Component) null));

        final LoginStreakData data = store.get(STEVE_UUID);
        assertEquals(1, data.getStreakDays());
        verify(player).sendMessage("Welcome, Steve! You are now on a 1 day streak!");
    }

    @Test
    void consecutiveDayLogin_streakIncrements() throws Exception {
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        store.putOrUpdate(STEVE_UUID, new LoginStreakData(STEVE_UUID, 2, LocalDate.of(2026, 11, 29)));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        // 2026-11-30 12:00 UTC = 2026-11-30 06:00 CST
        final LoginStreakListener listener = new LoginStreakListener(store,
                Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), CT));
        listener.onPlayerJoin(new PlayerJoinEvent(player, (Component) null));

        final LoginStreakData data = store.get(STEVE_UUID);
        assertEquals(3, data.getStreakDays());
        verify(player).sendMessage("Welcome, Steve! You are now on a 3 day streak!");
    }

    @Test
    void gapLogin_streakResets() throws Exception {
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        store.putOrUpdate(STEVE_UUID, new LoginStreakData(STEVE_UUID, 10, LocalDate.of(2026, 11, 28)));

        final Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(STEVE_UUID);
        when(player.getName()).thenReturn("Steve");

        final LoginStreakListener listener = new LoginStreakListener(store,
                Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), CT));
        listener.onPlayerJoin(new PlayerJoinEvent(player, (Component) null));

        final LoginStreakData data = store.get(STEVE_UUID);
        assertEquals(1, data.getStreakDays());
        verify(player).sendMessage("Welcome, Steve! You are now on a 1 day streak!");
    }
}
