package com.scally.serverutils.loginstreak;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginStreakStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void saveAndLoad_roundTrip() throws IOException {
        final UUID owner = UUID.randomUUID();
        final LocalDate lastLogin = LocalDate.of(2026, 11, 29);
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        store.putOrUpdate(owner, new LoginStreakData(owner, 5, lastLogin));
        store.save();

        final LoginStreakStore loaded = new LoginStreakStore(tempDir.toFile());
        loaded.load();

        final LoginStreakData data = loaded.get(owner);
        assertTrue(data != null);
        assertEquals(5, data.getStreakDays());
        assertEquals(lastLogin, data.getLastLoginDate());
    }

    @Test
    void get_returnsNullForUnknownPlayer() {
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        store.load();
        assertNull(store.get(UUID.randomUUID()));
    }

    @Test
    void putOrUpdate_and_get_returnSameInstance() {
        final UUID owner = UUID.randomUUID();
        final LoginStreakStore store = new LoginStreakStore(tempDir.toFile());
        final LoginStreakData data = new LoginStreakData(owner, 3, LocalDate.of(2026, 11, 28));
        store.putOrUpdate(owner, data);
        assertSame(data, store.get(owner));
    }
}
