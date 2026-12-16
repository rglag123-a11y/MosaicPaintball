package pl.przekonanie.paintballplus.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.game.GameManager;
import pl.przekonanie.paintballplus.model.PaintballTeam;
import pl.przekonanie.paintballplus.util.TextUtil;

import java.util.*;

public final class TeamGuiManager {
    private final PaintballPlusPlugin plugin;
    private final GameManager game;
    private final MessageManager messages;
    private final Map<Integer, PaintballTeam> slotTeams = new HashMap<>();

    public TeamGuiManager(PaintballPlusPlugin plugin, GameManager game, MessageManager messages) {
        this.plugin = plugin;
        this.game = game;
        this.messages = messages;
    }

    public void open(Player player) {
        slotTeams.clear();
        int rows = Math.max(1, Math.min(6, plugin.getConfig().getInt("gui.rows", 3)));
        Inventory inv = Bukkit.createInventory(null, rows * 9, TextUtil.color(plugin.getConfig().getString("gui.title", "")));
        if (plugin.getConfig().getBoolean("gui.filler.enabled", true)) {
            ItemStack filler = simpleItem(plugin.getConfig().getString("gui.filler.material", "BLACK_STAINED_GLASS_PANE"),
                    plugin.getConfig().getString("gui.filler.display-name", " "), plugin.getConfig().getStringList("gui.filler.lore"), Map.of());
            for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, filler);
        }
        for (PaintballTeam team : PaintballTeam.values()) {
            String path = "gui.teams." + team.id();
            int slot = plugin.getConfig().getInt(path + ".slot", defaultSlot(team));
            if (slot < 0 || slot >= inv.getSize()) continue;
            Map<String, String> placeholders = Map.of(
                    "%players%", String.valueOf(game.teamSize(team)),
                    "%team%", TextUtil.legacy(team.coloredName()),
                    "%status%", game.teamJoinStatus(team)
            );
            ItemStack icon = simpleItem(plugin.getConfig().getString(path + ".material", team.defaultIcon().name()),
                    TextUtil.replace(plugin.getConfig().getString(path + ".display-name", team.coloredName() + " &7(%players%/4)"), placeholders),
                    TextUtil.replaceList(plugin.getConfig().getStringList(path + ".lore"), placeholders), placeholders);
            inv.setItem(slot, icon);
            slotTeams.put(slot, team);
        }
        player.openInventory(inv);
    }

    public boolean isTeamGui(String title) {
        return TextUtil.stripColorCodes(TextUtil.legacy(plugin.getConfig().getString("gui.title", ""))).equals(TextUtil.stripColorCodes(title));
    }

    public void handleClick(Player player, int slot) {
        PaintballTeam team = slotTeams.get(slot);
        if (team == null) return;
        game.playSound(player, "gui.click-sound");
        if (game.teamSize(team) >= 4) {
            messages.send(player, "team-full");
            game.playSound(player, "sounds.click-deny");
            return;
        }
        if (!game.canJoinTeamByBalance(team)) {
            messages.send(player, "team-balance-deny");
            game.playSound(player, "sounds.click-deny");
            return;
        }
        if (game.joinTeam(player, team)) player.closeInventory();
    }

    private ItemStack simpleItem(String materialName, String name, List<String> lore, Map<String, String> placeholders) {
        Material material = Material.matchMaterial(materialName == null ? "STONE" : materialName);
        if (material == null) material = Material.STONE;
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.color(TextUtil.replace(name, placeholders)));
            meta.lore(TextUtil.colorList(TextUtil.replaceList(lore, placeholders)));
            item.setItemMeta(meta);
        }
        return item;
    }

    private int defaultSlot(PaintballTeam team) {
        return switch (team) { case RED -> 10; case GREEN -> 12; case YELLOW -> 14; case BLUE -> 16; };
    }
}
