package com.scally.serverutils;

import com.scally.serverutils.blocks.BlocksCommandExecutor;
import com.scally.serverutils.bootstrap.BootstrapCommandExecutor;
import com.scally.serverutils.bootstrap.PaulBootstrapCommandExecutor;
import com.scally.serverutils.distribution.DistCommandExecutor;
import com.scally.serverutils.distribution.DistTabCompleter;
import com.scally.serverutils.distribution.SavedDistributionStore;
import com.scally.serverutils.fillcontainer.FillContainerCommandExecutor;
import com.scally.serverutils.fillcontainer.FillContainersCommandExecutor;
import com.scally.serverutils.activity.ActivityPointsCommandExecutor;
import com.scally.serverutils.activity.ActivityPointsListener;
import com.scally.serverutils.activity.ActivityPointsStore;
import com.scally.serverutils.loginstreak.LoginStreakListener;
import com.scally.serverutils.loginstreak.LoginStreakStore;
import com.scally.serverutils.loginstreak.StreaksCommandExecutor;
import com.scally.serverutils.logs.LogsCommandExecutor;
import com.scally.serverutils.shelves.ShelvesCommandExecutor;
import com.scally.serverutils.slabs.SlabsCommandExecutor;
import com.scally.serverutils.stairs.StairsCommandExecutor;
import com.scally.serverutils.trapdoors.TrapDoorsCommandExecutor;
import com.scally.serverutils.undo.UndoCommandExecutor;
import com.scally.serverutils.undo.UndoManager;
import com.scally.serverutils.walls.WallsCommandExecutor;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;

public final class ServerUtils extends JavaPlugin {

    public static final int VOLUME_LIMIT = 64 * 64 * 64;

    private final UndoManager undoManager = UndoManager.getInstance();
    private LoginStreakStore loginStreakStore;
    private ActivityPointsStore activityPointsStore;

    @Override
    public void onEnable() {
        // Plugin startup logic
        this.getCommand("bootstrap").setExecutor(new BootstrapCommandExecutor());
        this.getCommand("paul").setExecutor(new PaulBootstrapCommandExecutor());
        this.getCommand("slabs").setExecutor(new SlabsCommandExecutor(undoManager));
        this.getCommand("stairs").setExecutor(new StairsCommandExecutor(undoManager));
        this.getCommand("shelves").setExecutor(new ShelvesCommandExecutor(undoManager));
        this.getCommand("fill-container").setExecutor(new FillContainerCommandExecutor());
        this.getCommand("fill-containers").setExecutor(new FillContainersCommandExecutor());
        this.getCommand("s-undo").setExecutor(new UndoCommandExecutor(undoManager));
        this.getCommand("trapdoors").setExecutor(new TrapDoorsCommandExecutor(undoManager));
        this.getCommand("walls").setExecutor(new WallsCommandExecutor(undoManager));
        this.getCommand("blocks").setExecutor(new BlocksCommandExecutor(undoManager));
        this.getCommand("logs").setExecutor(new LogsCommandExecutor(undoManager));

        final SavedDistributionStore savedDistributionStore = new SavedDistributionStore(getDataFolder());
        savedDistributionStore.load();
        this.getCommand("dist").setExecutor(new DistCommandExecutor(savedDistributionStore));
        this.getCommand("dist").setTabCompleter(new DistTabCompleter(savedDistributionStore));

        this.loginStreakStore = new LoginStreakStore(getDataFolder());
        this.loginStreakStore.load();
        getServer().getPluginManager().registerEvents(new LoginStreakListener(this.loginStreakStore), this);
        this.getCommand("streaks").setExecutor(new StreaksCommandExecutor(this.loginStreakStore));

        this.activityPointsStore = new ActivityPointsStore(getDataFolder());
        this.activityPointsStore.load();
        getServer().getPluginManager().registerEvents(new ActivityPointsListener(this.activityPointsStore), this);
        this.getCommand("points").setExecutor(new ActivityPointsCommandExecutor(this.activityPointsStore));
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        if (this.loginStreakStore != null) {
            try {
                this.loginStreakStore.save();
            } catch (IOException ignored) {
            }
        }
        if (this.activityPointsStore != null) {
            try {
                this.activityPointsStore.save();
            } catch (IOException ignored) {
            }
        }
    }
}
