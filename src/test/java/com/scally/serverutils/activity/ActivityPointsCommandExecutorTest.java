package com.scally.serverutils.activity;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActivityPointsCommandExecutorTest {

    @TempDir
    Path tempDir;

    private static final ZoneId CT = ZoneId.of("America/Chicago");
    private static final UUID ALICE_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB_UUID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CAROL_UUID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    void leaderboard_showsMonthsWonThenCurrentMonthWithDeficit() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.putOrUpdate(ALICE_UUID, new ActivityPointsData(ALICE_UUID, 550, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(BOB_UUID, new ActivityPointsData(BOB_UUID, 450, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(CAROL_UUID, new ActivityPointsData(CAROL_UUID, 200, 0, LocalDate.of(2026, 12, 6)));

        final List<String> messages = runCommand(store);

        // Months Won header + 3 players (all zero wins, alphabetical, tied rank),
        // divider, month header, then 3 standings entries.
        assertEquals(9, messages.size());
        assertTrue(messages.get(0).contains("Months Won"));
        assertTrue(messages.get(1).contains("1. "));
        assertTrue(messages.get(1).contains("Alice"));
        assertTrue(messages.get(1).contains("0 months"));
        assertTrue(messages.get(3).contains("Carol"));
        assertTrue(messages.get(5).contains("December 2026"));
        assertTrue(messages.get(6).contains("Alice"));
        assertTrue(messages.get(6).contains("550 points"));
        assertFalse(messages.get(6).contains("(-"), "leader should have no deficit");
        assertTrue(messages.get(7).contains("Bob"));
        assertTrue(messages.get(7).contains("450 points"));
        assertTrue(messages.get(7).contains("(-100)"));
        assertTrue(messages.get(8).contains("Carol"));
        assertTrue(messages.get(8).contains("200 points"));
        // Deficit is against first place (550 - 200), not against Bob (450 - 200).
        assertTrue(messages.get(8).contains("(-350)"));
    }

    @Test
    void leaderboard_tiedForFirst_sharesRankAndShowsNoDeficit() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.putOrUpdate(ALICE_UUID, new ActivityPointsData(ALICE_UUID, 550, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(BOB_UUID, new ActivityPointsData(BOB_UUID, 550, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(CAROL_UUID, new ActivityPointsData(CAROL_UUID, 100, 0, LocalDate.of(2026, 12, 6)));

        final List<String> messages = runCommand(store);

        assertEquals(9, messages.size());
        assertTrue(messages.get(6).contains("1. "));
        assertTrue(messages.get(7).contains("1. "));
        assertFalse(messages.get(6).contains("(-"));
        assertFalse(messages.get(7).contains("(-"));
        // Competition ranking: the player behind a two-way tie for first is rank 3.
        assertTrue(messages.get(8).contains("3. "));
    }

    @Test
    void leaderboard_afterRollover_showsWinnerAndResetStandings() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.putOrUpdate(ALICE_UUID, new ActivityPointsData(ALICE_UUID, 550, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(BOB_UUID, new ActivityPointsData(BOB_UUID, 450, 0, LocalDate.of(2026, 12, 6)));
        // Close out December; the command runs in January.
        store.rolloverIfNeeded(YearMonth.of(2026, 12));
        store.rolloverIfNeeded(YearMonth.of(2027, 1));

        final List<String> messages = runCommand(store,
                Clock.fixed(Instant.parse("2027-01-15T12:00:00Z"), CT));

        assertTrue(messages.get(1).contains("Alice"));
        assertTrue(messages.get(1).contains("1 month"));
        assertTrue(messages.get(2).contains("Bob"));
        assertTrue(messages.get(2).contains("0 months"));
        assertTrue(messages.get(4).contains("January 2027"));
        assertTrue(messages.get(5).contains("0 points"));
        assertTrue(messages.get(6).contains("0 points"));
    }

    @Test
    void leaderboard_empty_showsNoPointsMessage() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());

        final List<String> messages = runCommand(store);

        assertEquals(2, messages.size());
        assertTrue(messages.get(1).contains("No points recorded yet."));
    }

    private List<String> runCommand(ActivityPointsStore store) {
        return runCommand(store, Clock.fixed(Instant.parse("2026-12-15T12:00:00Z"), CT));
    }

    private List<String> runCommand(ActivityPointsStore store, Clock clock) {
        final ActivityPointsCommandExecutor executor = new ActivityPointsCommandExecutor(store, clock);
        final CommandSender sender = mock(CommandSender.class);
        final Command command = mock(Command.class);

        final OfflinePlayer alice = offlinePlayer("Alice");
        final OfflinePlayer bob = offlinePlayer("Bob");
        final OfflinePlayer carol = offlinePlayer("Carol");

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getOfflinePlayer(ALICE_UUID)).thenReturn(alice);
            bukkit.when(() -> Bukkit.getOfflinePlayer(BOB_UUID)).thenReturn(bob);
            bukkit.when(() -> Bukkit.getOfflinePlayer(CAROL_UUID)).thenReturn(carol);

            assertTrue(executor.onCommand(sender, command, "points", new String[]{}));
        }

        final ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(sender, org.mockito.Mockito.atLeastOnce()).sendMessage(captor.capture());
        return captor.getAllValues();
    }

    private static OfflinePlayer offlinePlayer(String name) {
        final OfflinePlayer player = mock(OfflinePlayer.class);
        when(player.getName()).thenReturn(name);
        return player;
    }
}
