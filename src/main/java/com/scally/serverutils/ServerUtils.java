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
import com.scally.serverutils.logs.LogsCommandExecutor;
import com.scally.serverutils.shelves.ShelvesCommandExecutor;
import com.scally.serverutils.slabs.SlabsCommandExecutor;
import com.scally.serverutils.stairs.StairsCommandExecutor;
import com.scally.serverutils.trapdoors.TrapDoorsCommandExecutor;
import com.scally.serverutils.undo.UndoCommandExecutor;
import com.scally.serverutils.undo.UndoManager;
import com.scally.serverutils.walls.WallsCommandExecutor;
import com.scally.serverutils.worldedit.SavedDistributionPatternParser;
import com.scally.serverutils.worldedit.WorldEditCoordinates;
import org.jetbrains.annotations.NotNull;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.logging.Level;

public final class ServerUtils extends JavaPlugin {

    public static final int VOLUME_LIMIT = 64 * 64 * 64;

    private final UndoManager undoManager = UndoManager.getInstance();
    private ActivityPointsStore activityPointsStore;

    @Override
    public void onEnable() {
        // Load every plugin class now, while the jar on disk is still the one this
        // classloader opened. The deploy workflow hot-swaps the jar under the running
        // server; without this, the first lazy load of a not-yet-loaded class after a
        // swap can throw NoClassDefFoundError (see ClassPreloader). A reboot is still
        // what actually loads new code.
        final int preloaded = ClassPreloader.preloadFromJar(
                getFile(), getClassLoader(), message -> getLogger().warning(message));
        getLogger().info("Preloaded " + preloaded + " plugin classes");

        // Plugin startup logic
        registerCommand("bootstrap", new BootstrapCommandExecutor());
        registerCommand("paul", new PaulBootstrapCommandExecutor());
        registerCommand("slabs", new SlabsCommandExecutor(undoManager));
        registerCommand("stairs", new StairsCommandExecutor(undoManager));
        registerCommand("shelves", new ShelvesCommandExecutor(undoManager));
        registerCommand("fill-container", new FillContainerCommandExecutor());
        registerCommand("fill-containers", new FillContainersCommandExecutor());
        registerCommand("s-undo", new UndoCommandExecutor(undoManager));
        registerCommand("trapdoors", new TrapDoorsCommandExecutor(undoManager));
        registerCommand("walls", new WallsCommandExecutor(undoManager));
        registerCommand("blocks", new BlocksCommandExecutor(undoManager));
        registerCommand("logs", new LogsCommandExecutor(undoManager));

        final SavedDistributionStore savedDistributionStore = new SavedDistributionStore(getDataFolder());
        savedDistributionStore.load();
        registerCommand("dist", new DistCommandExecutor(savedDistributionStore));
        getCommand("dist").setTabCompleter(new DistTabCompleter(savedDistributionStore));
        if (WorldEditCoordinates.isWorldEditEnabled()) {
            // Lets WorldEdit patterns reference saved distributions, e.g. //replace dirt_path @town_path.
            SavedDistributionPatternParser.register(savedDistributionStore);
        }

        this.activityPointsStore = new ActivityPointsStore(getDataFolder());
        this.activityPointsStore.load();
        if (this.activityPointsStore.rolloverIfNeeded(YearMonth.now(ZoneId.of("America/Chicago")))) {
            try {
                this.activityPointsStore.save();
            } catch (IOException e) {
                getLogger().warning("Failed to persist activity points rollover: " + e.getMessage());
            }
        }
        getServer().getPluginManager().registerEvents(new ActivityPointsListener(this.activityPointsStore), this);
        registerCommand("points", new ActivityPointsCommandExecutor(this.activityPointsStore));
    }

    /**
     * Registers a command executor, logging a warning if the command is not declared in {@code plugin.yml}.
     *
     * <p>This guards against {@code NullPointerException} from {@link #getCommand(String)} returning
     * null when a command is missing from the plugin descriptor.
     */
    private void registerCommand(@NotNull String name, @NotNull CommandExecutor executor) {
        final PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().log(Level.WARNING, "Command '{0}' is not declared in plugin.yml — skipping registration", name);
            return;
        }
        command.setExecutor(executor);
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        if (this.activityPointsStore != null) {
            try {
                this.activityPointsStore.save();
            } catch (IOException ignored) {
            }
        }
    }
}
