package com.scally.serverutils.bootstrap;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BootstrapCommandExecutorTest {

    @Mock
    private Command command;

    private ServerMock server;
    private Player player;
    private BootstrapCommandExecutor executor;

    @BeforeEach
    public void before() {
        server = MockBukkit.mock();
        player = server.addPlayer();
        executor = new BootstrapCommandExecutor();
        MockitoAnnotations.openMocks(this);
    }

    @AfterEach
    public void after() {
        MockBukkit.unmock();
    }

    @Test
    public void bootstrap_equipsElytraAndFireworkRocket() {
        assertTrue(executor.onCommand(player, command, "bootstrap", new String[0]));

        // Equipment is written through indexed inventory slots so Paper sends
        // the owning client slot updates. Assert both the equipment view and
        // the underlying inventory slots.
        assertEquals(Material.ELYTRA, player.getEquipment().getChestplate().getType());
        assertEquals(Material.FIREWORK_ROCKET, player.getEquipment().getItemInOffHand().getType());
        assertEquals(Material.ELYTRA, player.getInventory().getItem(PlayerInventorySlots.CHESTPLATE).getType());
        assertEquals(Material.FIREWORK_ROCKET, player.getInventory().getItem(PlayerInventorySlots.OFF_HAND).getType());

        // Hotbar items are placed in the inventory as before.
        assertEquals(Material.DEBUG_STICK, player.getInventory().getItem(0).getType());
        assertEquals(Material.WOODEN_AXE, player.getInventory().getItem(1).getType());
    }
}
