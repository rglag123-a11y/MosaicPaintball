package pl.przekonanie.paintballplus.model;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class PlayerState {
    private final ItemStack[] contents;
    private final ItemStack[] armor;
    private final ItemStack offhand;
    private final int level;
    private final float exp;
    private final double health;
    private final int food;
    private final float saturation;
    private final GameMode gameMode;
    private final Location location;
    private final List<PotionEffect> effects;

    public PlayerState(ItemStack[] contents, ItemStack[] armor, ItemStack offhand, int level, float exp, double health, int food,
                       float saturation, GameMode gameMode, Location location, Collection<PotionEffect> effects) {
        this.contents = contents == null ? new ItemStack[0] : contents.clone();
        this.armor = armor == null ? new ItemStack[0] : armor.clone();
        this.offhand = offhand == null ? null : offhand.clone();
        this.level = level;
        this.exp = exp;
        this.health = health;
        this.food = food;
        this.saturation = saturation;
        this.gameMode = gameMode;
        this.location = location == null ? null : location.clone();
        this.effects = new ArrayList<>(effects);
    }

    public static PlayerState capture(Player player) {
        return new PlayerState(player.getInventory().getStorageContents().clone(), player.getInventory().getArmorContents().clone(),
                player.getInventory().getItemInOffHand().clone(), player.getLevel(), player.getExp(), player.getHealth(), player.getFoodLevel(),
                player.getSaturation(), player.getGameMode(), player.getLocation().clone(), player.getActivePotionEffects());
    }

    public void restore(Player player, boolean teleportPrevious, boolean teleportWorldSpawn) {
        player.getInventory().clear();
        player.getInventory().setStorageContents(normalize(contents, player.getInventory().getStorageContents().length));
        player.getInventory().setArmorContents(normalize(armor, 4));
        player.getInventory().setItemInOffHand(offhand == null ? null : offhand.clone());
        player.setLevel(level);
        player.setExp(exp);
        player.setFoodLevel(food);
        player.setSaturation(saturation);
        player.setGameMode(gameMode);
        new ArrayList<>(player.getActivePotionEffects()).forEach(effect -> player.removePotionEffect(effect.getType()));
        effects.forEach(player::addPotionEffect);
        player.setHealth(Math.min(player.getMaxHealth(), Math.max(1.0, health)));
        if (teleportPrevious && location != null) player.teleport(location);
        else if (teleportWorldSpawn && player.getWorld() != null) player.teleport(player.getWorld().getSpawnLocation());
        player.updateInventory();
    }

    private ItemStack[] normalize(ItemStack[] source, int size) {
        ItemStack[] normalized = new ItemStack[size];
        if (source == null) return normalized;
        System.arraycopy(source, 0, normalized, 0, Math.min(source.length, size));
        return normalized;
    }

    public void save(ConfigurationSection section) {
        section.set("contents", contents);
        section.set("armor", armor);
        section.set("offhand", offhand);
        section.set("level", level);
        section.set("exp", exp);
        section.set("health", health);
        section.set("food", food);
        section.set("saturation", saturation);
        section.set("gamemode", gameMode.name());
        section.set("location", location);
        section.set("effects", effects);
    }

    @SuppressWarnings("unchecked")
    public static PlayerState load(ConfigurationSection section) {
        if (section == null) return null;
        List<ItemStack> contentList = (List<ItemStack>) section.getList("contents", new ArrayList<>());
        List<ItemStack> armorList = (List<ItemStack>) section.getList("armor", new ArrayList<>());
        ItemStack[] contents = contentList.toArray(new ItemStack[0]);
        ItemStack[] armor = armorList.toArray(new ItemStack[0]);
        ItemStack offhand = section.getItemStack("offhand");
        GameMode gm = GameMode.valueOf(section.getString("gamemode", GameMode.SURVIVAL.name()));
        List<PotionEffect> effects = (List<PotionEffect>) section.getList("effects", new ArrayList<>());
        return new PlayerState(contents, armor, offhand, section.getInt("level"), (float) section.getDouble("exp"), section.getDouble("health", 20.0),
                section.getInt("food", 20), (float) section.getDouble("saturation", 5.0), gm, section.getLocation("location"), effects);
    }
}
