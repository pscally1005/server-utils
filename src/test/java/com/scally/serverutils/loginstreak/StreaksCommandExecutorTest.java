package com.scally.serverutils.loginstreak;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class StreaksCommandExecutorTest {

    @TempDir
    private Path tempDir;

    private ServerMock server;
    private LoginStreakStore store;
    private StreaksCommandExecutor executor;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        store = new LoginStreakStore(tempDir.toFile());
        store.load();
        executor = new StreaksCommandExecutor(store);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void leaderboard_ordersDescending_andIncludesOnlyActiveNonZeroStreaks() {
        final ZoneId ct = ZoneId.of("America/Chicago");
        final LocalDate today = LocalDate.now(ct);
        final LocalDate yesterday = today.minusDays(1);

        final PlayerMock steve = server.addPlayer("Steve");
        final PlayerMock pat = server.addPlayer("Pat");
        final PlayerMock bob = server.addPlayer("Bob");
        final PlayerMock alice = server.addPlayer("Alice");

        // Active streaks (logged in today or yesterday)
        store.putOrUpdate(steve.getUniqueId(), new LoginStreakData(steve.getUniqueId(), 5, today));
        store.putOrUpdate(pat.getUniqueId(), new LoginStreakData(pat.getUniqueId(), 3, today));
        // Bob logged in yesterday -> still active
        store.putOrUpdate(bob.getUniqueId(), new LoginStreakData(bob.getUniqueId(), 10, yesterday));
        // Alice logged in today but has a zero streak -> not active
        store.putOrUpdate(alice.getUniqueId(), new LoginStreakData(alice.getUniqueId(), 0, today));

        final PlayerMock viewer = server.addPlayer("Viewer");
        final Command command = mock(Command.class);

        assertTrue(executor.onCommand(viewer, command, "streaks", new String[]{}));

        viewer.assertSaid(ChatColor.GOLD + "=== Top Streaks ===");
        viewer.assertSaid(ChatColor.WHITE + "1. " + ChatColor.YELLOW + "Bob" + ChatColor.WHITE + " — 10 day streak");
        viewer.assertSaid(ChatColor.WHITE + "2. " + ChatColor.YELLOW + "Steve" + ChatColor.WHITE + " — 5 day streak");
        viewer.assertSaid(ChatColor.WHITE + "3. " + ChatColor.YELLOW + "Pat" + ChatColor.WHITE + " — 3 day streak");
        assertThrows(AssertionError.class, () -> viewer.assertSaid(ChatColor.YELLOW + "Alice"));
    }

    @Test
    void noActiveStreaks_showsMessage() {
        final ZoneId ct = ZoneId.of("America/Chicago");
        final LocalDate today = LocalDate.now(ct);
        final LocalDate yesterday = today.minusDays(1);
        final LocalDate dayBeforeYesterday = today.minusDays(2);

        final PlayerMock bob = server.addPlayer("Bob");
        // Bob logged in day before yesterday -> not active (gap of multiple days)
        store.putOrUpdate(bob.getUniqueId(), new LoginStreakData(bob.getUniqueId(), 10, dayBeforeYesterday));

        final PlayerMock viewer = server.addPlayer("Viewer");
        final Command command = mock(Command.class);

        assertTrue(executor.onCommand(viewer, command, "streaks", new String[]{}));

        viewer.assertSaid(ChatColor.GOLD + "=== Top Streaks ===");
        viewer.assertSaid(ChatColor.RED + "No active streaks right now.");
        assertThrows(AssertionError.class, () -> viewer.assertSaid(ChatColor.YELLOW + "Bob"));
    }
}
