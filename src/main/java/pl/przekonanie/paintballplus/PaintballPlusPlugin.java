package pl.przekonanie.paintballplus;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import pl.przekonanie.paintballplus.command.PaintballCommand;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.game.GameManager;
import pl.przekonanie.paintballplus.gui.TeamGuiManager;
import pl.przekonanie.paintballplus.listener.CommandAccessListener;
import pl.przekonanie.paintballplus.listener.GameListener;
import pl.przekonanie.paintballplus.listener.GuiListener;
import pl.przekonanie.paintballplus.listener.SelectionListener;
import pl.przekonanie.paintballplus.storage.StorageManager;

public final class PaintballPlusPlugin extends JavaPlugin {
    private StorageManager storageManager;
    private MessageManager messageManager;
    private GameManager gameManager;
    private TeamGuiManager teamGuiManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResourceIfMissing("permissions.yml");
        saveResourceIfMissing("arena.yml");
        saveResourceIfMissing("teams.yml");

        this.storageManager = new StorageManager(this);
        this.messageManager = new MessageManager(this);
        this.gameManager = new GameManager(this, storageManager, messageManager);
        this.teamGuiManager = new TeamGuiManager(this, gameManager, messageManager);

        PaintballCommand command = new PaintballCommand(this, gameManager, teamGuiManager, messageManager, storageManager);
        PluginCommand pluginCommand = getCommand("paintball");
        if (pluginCommand != null) {
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }

        getServer().getPluginManager().registerEvents(new CommandAccessListener(gameManager, teamGuiManager, messageManager), this);
        getServer().getPluginManager().registerEvents(new GameListener(this, gameManager, messageManager), this);
        getServer().getPluginManager().registerEvents(new GuiListener(teamGuiManager), this);
        getServer().getPluginManager().registerEvents(new SelectionListener(this, gameManager, messageManager), this);

        gameManager.recoverOnlinePlayersIfNeeded();
        getLogger().info("PaintballPlus wlaczony. Autor: przek0nanie_. Wszelkie prawa zastrzezone.");
    }

    @Override
    public void onDisable() {
        if (gameManager != null) {
            gameManager.shutdownSafely();
        }
    }

    public void reloadAll() {
        reloadConfig();
        storageManager.reload();
        messageManager.reload();
        gameManager.reloadRuntimeSettings();
    }

    private void saveResourceIfMissing(String resourcePath) {
        if (!getDataFolder().toPath().resolve(resourcePath).toFile().exists()) {
            saveResource(resourcePath, false);
        }
    }

    public StorageManager storage() { return storageManager; }
    public MessageManager messages() { return messageManager; }
    public GameManager game() { return gameManager; }
    public TeamGuiManager gui() { return teamGuiManager; }
}
