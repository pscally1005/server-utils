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

public class PaulBootstrapCommandExecutorTest {

    @Mock
    private Command command;

    private ServerMock server;
    private Player player;
    private PaulBootstrapCommandExecutor executor;

    @BeforeEach
    public void before() {
        server = MockBukkit.mock();
        player = server.addPlayer();
        executor = new PaulBootstrapCommandExecutor();
        MockitoAnnotations.openMocks(this);
    }

    @AfterEach
    public void after() {
        MockBukkit.unmock();
    }

    @Test
    public void paul_equipsArmorElytraAndFireworkRocket() {
        assertTrue(executor.onCommand(player, command, "paul", new String[0]));

        // Equipment is written through indexed inventory slots so Paper sends
        // the owning client slot updates.
        assertEquals(Material.NETHERITE_HELMET, player.getInventory().getItem(PlayerInventorySlots.HELMET).getType());
        assertEquals(Material.ELYTRA, player.getInventory().getItem(PlayerInventorySlots.CHESTPLATE).getType());
        assertEquals(Material.NETHERITE_LEGGINGS, player.getInventory().getItem(PlayerInventorySlots.LEGGINGS).getType());
        assertEquals(Material.NETHERITE_BOOTS, player.getInventory().getItem(PlayerInventorySlots.BOOTS).getType());
        assertEquals(Material.FIREWORK_ROCKET, player.getInventory().getItem(PlayerInventorySlots.OFF_HAND).getType());
    }

    @Test
    public void paul_repeatedRunsKeepEquipment() {
        for (int run = 0; run < 2; run++) {
            assertTrue(executor.onCommand(player, command, "paul", new String[0]));
            assertEquals(Material.NETHERITE_HELMET,
                    player.getInventory().getItem(PlayerInventorySlots.HELMET).getType());
            assertEquals(Material.ELYTRA,
                    player.getInventory().getItem(PlayerInventorySlots.CHESTPLATE).getType());
            assertEquals(Material.NETHERITE_LEGGINGS,
                    player.getInventory().getItem(PlayerInventorySlots.LEGGINGS).getType());
            assertEquals(Material.NETHERITE_BOOTS,
                    player.getInventory().getItem(PlayerInventorySlots.BOOTS).getType());
            assertEquals(Material.FIREWORK_ROCKET,
                    player.getInventory().getItem(PlayerInventorySlots.OFF_HAND).getType());
        }
    }
}
