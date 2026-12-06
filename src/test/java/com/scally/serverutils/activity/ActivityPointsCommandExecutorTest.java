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
import java.time.LocalDate;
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

    private static final UUID ALICE_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB_UUID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID CAROL_UUID = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Test
    void leaderboard_showsDeficitBehindFirstPlace() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.putOrUpdate(ALICE_UUID, new ActivityPointsData(ALICE_UUID, 550, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(BOB_UUID, new ActivityPointsData(BOB_UUID, 450, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(CAROL_UUID, new ActivityPointsData(CAROL_UUID, 200, 0, LocalDate.of(2026, 12, 6)));

        final List<String> messages = runCommand(store);

        // messages.get(0) is the header; entries follow in descending points order.
        assertEquals(4, messages.size());
        assertTrue(messages.get(1).contains("Alice"));
        assertTrue(messages.get(1).contains("550 points"));
        assertFalse(messages.get(1).contains("(-"), "leader should have no deficit");
        assertTrue(messages.get(2).contains("Bob"));
        assertTrue(messages.get(2).contains("450 points"));
        assertTrue(messages.get(2).contains("(-100)"));
        assertTrue(messages.get(3).contains("Carol"));
        assertTrue(messages.get(3).contains("200 points"));
        // Deficit is against first place (550 - 200), not against Bob (450 - 200).
        assertTrue(messages.get(3).contains("(-350)"));
    }

    @Test
    void leaderboard_tiedForFirst_showsNoDeficit() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.putOrUpdate(ALICE_UUID, new ActivityPointsData(ALICE_UUID, 550, 0, LocalDate.of(2026, 12, 6)));
        store.putOrUpdate(BOB_UUID, new ActivityPointsData(BOB_UUID, 550, 0, LocalDate.of(2026, 12, 6)));

        final List<String> messages = runCommand(store);

        assertEquals(3, messages.size());
        assertFalse(messages.get(1).contains("(-"));
        assertFalse(messages.get(2).contains("(-"));
    }

    @Test
    void leaderboard_empty_showsNoPointsMessage() {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());

        final List<String> messages = runCommand(store);

        assertEquals(2, messages.size());
        assertTrue(messages.get(1).contains("No points recorded yet."));
    }

    private List<String> runCommand(ActivityPointsStore store) {
        final ActivityPointsCommandExecutor executor = new ActivityPointsCommandExecutor(store);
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
