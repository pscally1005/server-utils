package com.scally.serverutils.bootstrap;

/**
 * Player-inventory indexes for armor and off-hand slots.
 *
 * <p>Bootstrap commands write these slots through
 * {@code PlayerInventory.setItem(int, ItemStack)} rather than the
 * {@code EntityEquipment} setters. In Paper, the equipment setters update the
 * server-side equipment map without sending the owning client a container-slot
 * update, so the client can keep showing those slots as empty. The indexed
 * inventory setter sends that update.
 */
final class PlayerInventorySlots {

    static final int BOOTS = 36;
    static final int LEGGINGS = 37;
    static final int CHESTPLATE = 38;
    static final int HELMET = 39;
    static final int OFF_HAND = 40;

    private PlayerInventorySlots() {
    }
}
