package com.scally.serverutils.activity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivityPointsStoreTest {

    @TempDir
    Path tempDir;

    private static final UUID ALICE_UUID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB_UUID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private ActivityPointsStore storeWithDecemberPoints(int alicePoints, int bobPoints) {
        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.putOrUpdate(ALICE_UUID,
                new ActivityPointsData(ALICE_UUID, alicePoints, 0, LocalDate.of(2026, 12, 20)));
        store.putOrUpdate(BOB_UUID,
                new ActivityPointsData(BOB_UUID, bobPoints, 0, LocalDate.of(2026, 12, 20)));
        // Establish December as the current period without rolling over.
        assertFalse(store.rolloverIfNeeded(YearMonth.of(2026, 12)));
        return store;
    }

    @Test
    void rollover_crownsWinnerResetsPointsAndLogsSnapshot() {
        final ActivityPointsStore store = storeWithDecemberPoints(550, 450);

        assertTrue(store.rolloverIfNeeded(YearMonth.of(2027, 1)));

        assertEquals(YearMonth.of(2027, 1), store.getCurrentPeriod());
        assertEquals(0, store.get(ALICE_UUID).getMonthlyPoints());
        assertEquals(0, store.get(BOB_UUID).getMonthlyPoints());

        final MonthlyResult december = store.getHistory().get(YearMonth.of(2026, 12));
        assertEquals(List.of(ALICE_UUID), december.winners());
        assertEquals(550, december.winningPoints());
        assertEquals(Map.of(ALICE_UUID, 550, BOB_UUID, 450), december.standings());
        assertEquals(Map.of(ALICE_UUID, 1), store.getMonthsWon());
    }

    @Test
    void rollover_tie_bothPlayersWin() {
        final ActivityPointsStore store = storeWithDecemberPoints(500, 500);

        assertTrue(store.rolloverIfNeeded(YearMonth.of(2027, 1)));

        final MonthlyResult december = store.getHistory().get(YearMonth.of(2026, 12));
        assertEquals(2, december.winners().size());
        assertTrue(december.winners().containsAll(List.of(ALICE_UUID, BOB_UUID)));
        assertEquals(Map.of(ALICE_UUID, 1, BOB_UUID, 1), store.getMonthsWon());
    }

    @Test
    void rollover_nobodyScored_noWinner() {
        final ActivityPointsStore store = storeWithDecemberPoints(0, 0);

        assertTrue(store.rolloverIfNeeded(YearMonth.of(2027, 1)));

        final MonthlyResult december = store.getHistory().get(YearMonth.of(2026, 12));
        assertTrue(december.winners().isEmpty());
        assertEquals(0, december.winningPoints());
        assertTrue(store.getMonthsWon().isEmpty());
    }

    @Test
    void rollover_sameMonth_doesNothing() {
        final ActivityPointsStore store = storeWithDecemberPoints(550, 450);

        assertFalse(store.rolloverIfNeeded(YearMonth.of(2026, 12)));

        assertEquals(550, store.get(ALICE_UUID).getMonthlyPoints());
        assertTrue(store.getHistory().isEmpty());
    }

    @Test
    void rollover_multiMonthGap_closesOnlyStoredMonth() {
        final ActivityPointsStore store = storeWithDecemberPoints(550, 450);

        // Server offline through January and February; next activity is in March.
        assertTrue(store.rolloverIfNeeded(YearMonth.of(2027, 3)));

        assertEquals(YearMonth.of(2027, 3), store.getCurrentPeriod());
        assertEquals(1, store.getHistory().size());
        assertTrue(store.getHistory().containsKey(YearMonth.of(2026, 12)));
    }

    @Test
    void rollover_isIdempotentWithinNewMonth() {
        final ActivityPointsStore store = storeWithDecemberPoints(550, 450);

        assertTrue(store.rolloverIfNeeded(YearMonth.of(2027, 1)));
        assertFalse(store.rolloverIfNeeded(YearMonth.of(2027, 1)));
        assertEquals(1, store.getHistory().size());
    }

    @Test
    void saveAndLoad_roundTripsPeriodHistoryAndPoints() throws Exception {
        final ActivityPointsStore store = storeWithDecemberPoints(550, 450);
        store.rolloverIfNeeded(YearMonth.of(2027, 1));
        store.get(ALICE_UUID).awardPoints(10, LocalDate.of(2027, 1, 5));
        store.save();

        final ActivityPointsStore reloaded = new ActivityPointsStore(tempDir.toFile());
        reloaded.load();

        assertEquals(YearMonth.of(2027, 1), reloaded.getCurrentPeriod());
        assertEquals(10, reloaded.get(ALICE_UUID).getMonthlyPoints());
        final MonthlyResult december = reloaded.getHistory().get(YearMonth.of(2026, 12));
        assertEquals(List.of(ALICE_UUID), december.winners());
        assertEquals(550, december.winningPoints());
        assertEquals(Map.of(ALICE_UUID, 550, BOB_UUID, 450), december.standings());
        assertEquals(Map.of(ALICE_UUID, 1), reloaded.getMonthsWon());
    }

    @Test
    void load_legacyLifetimeTotals_countTowardCurrentMonth() throws Exception {
        // Pre-monthly data file: lifetime totals under "total-points", no period or history.
        Files.writeString(tempDir.resolve("activity-points.yml"), """
                players:
                  %s:
                    total-points: 550
                    points-today: 12
                    points-date: '2026-12-20'
                  %s:
                    total-points: 450
                    points-today: 3
                    points-date: '2026-12-19'
                """.formatted(ALICE_UUID, BOB_UUID));

        final ActivityPointsStore store = new ActivityPointsStore(tempDir.toFile());
        store.load();

        assertEquals(550, store.get(ALICE_UUID).getMonthlyPoints());
        assertEquals(450, store.get(BOB_UUID).getMonthlyPoints());

        // The migrated points belong to December 2026 (the last points date), so a January
        // rollover check closes December and crowns Alice rather than crediting January.
        assertTrue(store.rolloverIfNeeded(YearMonth.of(2027, 1)));
        assertEquals(List.of(ALICE_UUID),
                store.getHistory().get(YearMonth.of(2026, 12)).winners());
    }
}
