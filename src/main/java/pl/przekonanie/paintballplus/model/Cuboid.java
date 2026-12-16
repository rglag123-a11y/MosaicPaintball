package pl.przekonanie.paintballplus.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Map;

public record Cuboid(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    public static Cuboid of(Location a, Location b) {
        if (a == null || b == null || a.getWorld() == null || b.getWorld() == null || !a.getWorld().equals(b.getWorld())) {
            throw new IllegalArgumentException("Punkty muszą być w tym samym świecie.");
        }
        return new Cuboid(a.getWorld().getName(), Math.min(a.getBlockX(), b.getBlockX()), Math.min(a.getBlockY(), b.getBlockY()), Math.min(a.getBlockZ(), b.getBlockZ()),
                Math.max(a.getBlockX(), b.getBlockX()), Math.max(a.getBlockY(), b.getBlockY()), Math.max(a.getBlockZ(), b.getBlockZ()));
    }

    public boolean contains(Location loc) {
        return loc != null && loc.getWorld() != null && loc.getWorld().getName().equals(worldName)
                && loc.getBlockX() >= minX && loc.getBlockX() <= maxX
                && loc.getBlockY() >= minY && loc.getBlockY() <= maxY
                && loc.getBlockZ() >= minZ && loc.getBlockZ() <= maxZ;
    }

    public World world() { return Bukkit.getWorld(worldName); }

    public Map<String, Object> serialize() {
        Map<String, Object> map = new HashMap<>();
        map.put("world", worldName); map.put("minX", minX); map.put("minY", minY); map.put("minZ", minZ);
        map.put("maxX", maxX); map.put("maxY", maxY); map.put("maxZ", maxZ);
        return map;
    }

    public static Cuboid fromSection(ConfigurationSection section) {
        if (section == null || section.getString("world") == null) return null;
        return new Cuboid(section.getString("world"), section.getInt("minX"), section.getInt("minY"), section.getInt("minZ"),
                section.getInt("maxX"), section.getInt("maxY"), section.getInt("maxZ"));
    }
}
