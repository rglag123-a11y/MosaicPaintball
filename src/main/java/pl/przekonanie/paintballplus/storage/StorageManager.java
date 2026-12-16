package pl.przekonanie.paintballplus.storage;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.model.Cuboid;
import pl.przekonanie.paintballplus.model.PaintballTeam;
import pl.przekonanie.paintballplus.model.PlayerState;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

public final class StorageManager {
    private final PaintballPlusPlugin plugin;
    private File arenaFile, teamsFile, inventoriesFile;
    private FileConfiguration arenaCfg, teamsCfg, inventoriesCfg;

    public StorageManager(PaintballPlusPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.getDataFolder().mkdirs();
        arenaFile = new File(plugin.getDataFolder(), "arena.yml");
        teamsFile = new File(plugin.getDataFolder(), "teams.yml");
        inventoriesFile = new File(plugin.getDataFolder(), "inventories.yml");
        createIfMissing(arenaFile); createIfMissing(teamsFile); createIfMissing(inventoriesFile);
        arenaCfg = YamlConfiguration.loadConfiguration(arenaFile);
        teamsCfg = YamlConfiguration.loadConfiguration(teamsFile);
        inventoriesCfg = YamlConfiguration.loadConfiguration(inventoriesFile);
    }

    private void createIfMissing(File file) {
        try { if (!file.exists()) file.createNewFile(); } catch (IOException e) { plugin.getLogger().log(Level.SEVERE, plugin.getConfig().getString("logs.file-create-failed", "").replace("%file%", file.getName()), e); }
    }

    public Cuboid getArena() { return Cuboid.fromSection(arenaCfg.getConfigurationSection("arena")); }
    public void setArena(Cuboid cuboid) { arenaCfg.set("arena", cuboid == null ? null : cuboid.serialize()); save(arenaCfg, arenaFile); }

    public Cuboid getTeamZone(PaintballTeam team) { return Cuboid.fromSection(teamsCfg.getConfigurationSection("teams." + team.id() + ".zone")); }
    public void setTeamZone(PaintballTeam team, Cuboid cuboid) { teamsCfg.set("teams." + team.id() + ".zone", cuboid == null ? null : cuboid.serialize()); save(teamsCfg, teamsFile); }

    public List<Location> getSpawns(PaintballTeam team) {
        List<?> raw = teamsCfg.getList("teams." + team.id() + ".spawns", new ArrayList<>());
        List<Location> result = new ArrayList<>();
        for (Object obj : raw) if (obj instanceof Location loc) result.add(loc);
        return result;
    }

    public void addSpawn(PaintballTeam team, Location location) {
        List<Location> spawns = getSpawns(team);
        spawns.add(location.clone());
        teamsCfg.set("teams." + team.id() + ".spawns", spawns);
        save(teamsCfg, teamsFile);
    }

    public void clearSpawns(PaintballTeam team) {
        teamsCfg.set("teams." + team.id() + ".spawns", new ArrayList<>());
        save(teamsCfg, teamsFile);
    }

    public boolean isSetupComplete() {
        if (getArena() == null) return false;
        for (PaintballTeam team : PaintballTeam.values()) {
            if (getTeamZone(team) == null || getSpawns(team).size() < 4) return false;
        }
        return true;
    }

    public void savePlayerState(UUID uuid, PlayerState state) {
        ConfigurationSection section = inventoriesCfg.createSection("players." + uuid);
        state.save(section);
        save(inventoriesCfg, inventoriesFile);
    }

    public PlayerState loadPlayerState(UUID uuid) {
        return PlayerState.load(inventoriesCfg.getConfigurationSection("players." + uuid));
    }

    public boolean hasPlayerState(UUID uuid) { return inventoriesCfg.isConfigurationSection("players." + uuid); }

    public Set<UUID> savedPlayerIds() {
        ConfigurationSection players = inventoriesCfg.getConfigurationSection("players");
        Set<UUID> ids = new HashSet<>();
        if (players != null) {
            for (String key : players.getKeys(false)) {
                try { ids.add(UUID.fromString(key)); } catch (IllegalArgumentException ignored) {}
            }
        }
        return ids;
    }

    public void removePlayerState(UUID uuid) { inventoriesCfg.set("players." + uuid, null); save(inventoriesCfg, inventoriesFile); }
    public void clearPlayerStates() { inventoriesCfg.set("players", null); save(inventoriesCfg, inventoriesFile); }

    private void save(FileConfiguration cfg, File file) {
        try { cfg.save(file); } catch (IOException e) { plugin.getLogger().log(Level.SEVERE, plugin.getConfig().getString("logs.file-save-failed", "").replace("%file%", file.getName()), e); }
    }
}
