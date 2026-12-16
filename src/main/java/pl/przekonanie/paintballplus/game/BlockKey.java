package pl.przekonanie.paintballplus.game;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

record BlockKey(String worldName, int x, int y, int z) {
    static BlockKey of(Block block) { return new BlockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()); }
    World world() { return Bukkit.getWorld(worldName); }
}
