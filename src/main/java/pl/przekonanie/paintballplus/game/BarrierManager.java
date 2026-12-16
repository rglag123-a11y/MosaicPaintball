package pl.przekonanie.paintballplus.game;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import pl.przekonanie.paintballplus.model.Cuboid;

import java.util.HashMap;
import java.util.Map;

public final class BarrierManager {
    private final Map<BlockKey, BlockData> changedBlocks = new HashMap<>();

    public void createShell(Cuboid cuboid) {
        World world = cuboid.world();
        if (world == null) return;
        int minY = Math.max(world.getMinHeight(), cuboid.minY());
        int maxY = Math.min(world.getMaxHeight() - 1, cuboid.maxY() + 2);
        for (int x = cuboid.minX(); x <= cuboid.maxX(); x++) {
            for (int y = minY; y <= maxY; y++) {
                place(world.getBlockAt(x, y, cuboid.minZ()));
                place(world.getBlockAt(x, y, cuboid.maxZ()));
            }
        }
        for (int z = cuboid.minZ(); z <= cuboid.maxZ(); z++) {
            for (int y = minY; y <= maxY; y++) {
                place(world.getBlockAt(cuboid.minX(), y, z));
                place(world.getBlockAt(cuboid.maxX(), y, z));
            }
        }
        for (int x = cuboid.minX(); x <= cuboid.maxX(); x++) {
            for (int z = cuboid.minZ(); z <= cuboid.maxZ(); z++) {
                place(world.getBlockAt(x, maxY, z));
            }
        }
    }

    private void place(Block block) {
        BlockKey key = BlockKey.of(block);
        changedBlocks.putIfAbsent(key, block.getBlockData().clone());
        block.setType(Material.BARRIER, false);
    }

    public void clear() {
        changedBlocks.forEach((key, data) -> {
            World world = key.world();
            if (world != null) world.getBlockAt(key.x(), key.y(), key.z()).setBlockData(data, false);
        });
        changedBlocks.clear();
    }
}
