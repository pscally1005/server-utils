package com.scally.serverutils.activity;

import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityManipulationDeduperTest {

    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID OTHER_PLAYER = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ENTITY = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID OTHER_ENTITY = UUID.fromString("44444444-4444-4444-4444-444444444444");

    @Test
    void firstReportInTick_isAcquired() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
    }

    @Test
    void duplicateReportsSameTick_areRejected() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
        // The AtEntity / InteractEntity / ArmorStandManipulate reports of one click.
        assertFalse(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
        assertFalse(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
    }

    @Test
    void sameClickNextTick_countsAgain_noCooldown() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 101));
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 102));
    }

    @Test
    void differentHandSameTick_countsSeparately() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.OFF_HAND, 100));
    }

    @Test
    void differentEntitySameTick_countsSeparately() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
        assertTrue(deduper.tryAcquire(PLAYER, OTHER_ENTITY, EquipmentSlot.HAND, 100));
    }

    @Test
    void differentPlayerSameTick_countsSeparately() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100));
        assertTrue(deduper.tryAcquire(OTHER_PLAYER, ENTITY, EquipmentSlot.HAND, 100));
    }

    @Test
    void nullHand_isTreatedAsItsOwnKey() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        assertTrue(deduper.tryAcquire(PLAYER, ENTITY, null, 100));
        assertFalse(deduper.tryAcquire(PLAYER, ENTITY, null, 100));
    }

    @Test
    void staleEntriesAreCleanedUpAsTicksAdvance() {
        final EntityManipulationDeduper deduper = new EntityManipulationDeduper();
        deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 100);
        deduper.tryAcquire(PLAYER, OTHER_ENTITY, EquipmentSlot.HAND, 100);
        assertEquals(2, deduper.size());
        deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 101);
        assertEquals(1, deduper.size());
        deduper.tryAcquire(PLAYER, ENTITY, EquipmentSlot.HAND, 500);
        assertEquals(1, deduper.size());
    }
}
