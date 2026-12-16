package pl.przekonanie.paintballplus.command;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.game.GameManager;
import pl.przekonanie.paintballplus.gui.TeamGuiManager;
import pl.przekonanie.paintballplus.model.Cuboid;
import pl.przekonanie.paintballplus.model.PaintballTeam;
import pl.przekonanie.paintballplus.model.SelectionSession;
import pl.przekonanie.paintballplus.model.SelectionType;
import pl.przekonanie.paintballplus.storage.StorageManager;
import pl.przekonanie.paintballplus.util.TextUtil;

import java.util.*;

public final class PaintballCommand implements CommandExecutor, TabCompleter {
    private final PaintballPlusPlugin plugin;
    private final GameManager game;
    private final TeamGuiManager gui;
    private final MessageManager messages;
    private final StorageManager storage;

    public PaintballCommand(PaintballPlusPlugin plugin, GameManager game, TeamGuiManager gui, MessageManager messages, StorageManager storage) {
        this.plugin = plugin; this.game = game; this.gui = gui; this.messages = messages; this.storage = storage;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { help(sender); return true; }
        String sub = normalize(args[0]);
        switch (sub) {
            case "start" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!hasPaintballPermission(player, "paintball.start")) { messages.send(player, "no-permission"); return true; }
                game.start(player);
            }
            case "stop" -> {
                if (!hasAdmin(sender)) { noPerm(sender); return true; }
                if (sender instanceof Player p) game.stopByCommand(p); else { game.stop(true, "console"); sendPrefixed(sender, "console-stopped"); }
            }
            case "dolacz" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!canJoin(player)) { messages.send(player, "no-permission"); return true; }
                if (game.phase() == pl.przekonanie.paintballplus.model.GamePhase.WAITING) { messages.send(player, "game-not-started"); return true; }
                if (game.phase() != pl.przekonanie.paintballplus.model.GamePhase.COUNTDOWN
                        && game.phase() != pl.przekonanie.paintballplus.model.GamePhase.RUNNING) { messages.send(player, "game-running"); return true; }
                gui.open(player);
            }
            case "wyznaczarene" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!hasAdmin(player)) { messages.send(player, "no-permission"); return true; }
                SelectionSession session = game.selections().get(player.getUniqueId());
                if (session != null && session.complete()) {
                    storage.setArena(session.cuboid());
                    messages.send(player, "selection-saved-arena");
                } else {
                    giveWand(player, SelectionType.ARENA);
                    game.selections().put(player.getUniqueId(), new SelectionSession(SelectionType.ARENA));
                    messages.send(player, "arena-wand-given");
                    messages.send(player, "arena-select-save-info");
                }
            }
            case "wyznaczdruzyne" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!hasAdmin(player)) { messages.send(player, "no-permission"); return true; }
                if (args.length >= 2) {
                    PaintballTeam team = PaintballTeam.fromInput(args[1]);
                    if (team == null) { messages.send(player, "unknown-team"); return true; }
                    SelectionSession session = game.selections().get(player.getUniqueId());
                    if (session == null || !session.complete()) { messages.send(player, "selection-incomplete-team"); return true; }
                    Cuboid cuboid = session.cuboid();
                    storage.setTeamZone(team, cuboid);
                    messages.send(player, "selection-saved-team", Map.of("%team%", TextUtil.legacy(team.coloredName())));
                } else {
                    giveWand(player, SelectionType.TEAM_ZONE);
                    game.selections().put(player.getUniqueId(), new SelectionSession(SelectionType.TEAM_ZONE));
                    messages.send(player, "team-wand-given");
                    messages.send(player, "team-select-save-info");
                }
            }
            case "wyznaczspawndruzyny" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!hasAdmin(player)) { messages.send(player, "no-permission"); return true; }
                if (args.length < 2) { messages.send(player, "usage-team-spawn"); return true; }
                PaintballTeam team = PaintballTeam.fromInput(args[1]);
                if (team == null) { messages.send(player, "unknown-team"); return true; }
                List<org.bukkit.Location> spawns = storage.getSpawns(team);
                if (spawns.size() >= 4) { messages.send(player, "spawn-full"); return true; }
                storage.addSpawn(team, player.getLocation());
                messages.send(player, "spawn-saved", Map.of("%team%", TextUtil.legacy(team.coloredName()), "%index%", String.valueOf(spawns.size() + 1)));
            }
            case "wyczyscspawny" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!hasAdmin(player)) { messages.send(player, "no-permission"); return true; }
                if (args.length < 2) { messages.send(player, "usage-clear-spawns"); return true; }
                PaintballTeam team = PaintballTeam.fromInput(args[1]);
                if (team == null) { messages.send(player, "unknown-team"); return true; }
                storage.clearSpawns(team); messages.send(player, "spawns-cleared", Map.of("%team%", TextUtil.legacy(team.coloredName())));
            }
            case "zapiszarene" -> {
                if (!(sender instanceof Player player)) { sender.sendMessage(TextUtil.legacy(messages.prefixedRaw("only-player"))); return true; }
                if (!hasAdmin(player)) { messages.send(player, "no-permission"); return true; }
                SelectionSession session = game.selections().get(player.getUniqueId());
                if (session == null || !session.complete()) { messages.send(player, "selection-incomplete"); return true; }
                storage.setArena(session.cuboid()); messages.send(player, "selection-saved-arena");
            }
            case "reload" -> {
                if (!hasAdmin(sender)) { noPerm(sender); return true; }
                plugin.reloadAll(); if (sender instanceof Player p) messages.send(p, "reload"); else sendPrefixed(sender, "console-reloaded");
            }
            default -> { noUnknown(sender); }
        }
        return true;
    }

    private void giveWand(Player player, SelectionType type) {
        ItemStack wand = new ItemStack(Material.STICK);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            String path = type == SelectionType.ARENA ? "wands.arena" : "wands.team-zone";
            meta.displayName(TextUtil.color(plugin.getConfig().getString(path + ".display-name", "")));
            meta.lore(TextUtil.colorList(plugin.getConfig().getStringList(path + ".lore")));
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "selection_wand"), PersistentDataType.STRING, type.name());
            wand.setItemMeta(meta);
        }
        player.getInventory().addItem(wand);
    }

    private void help(CommandSender sender) {
        for (String line : messages.rawList("help")) {
            sender.sendMessage(TextUtil.color(line));
        }
    }


    private boolean canJoin(Player player) {
        return hasPaintballPermission(player, "paintball.dolacz");
    }

    private boolean hasAdmin(CommandSender sender) {
        return sender.isOp() || sender.hasPermission("paintball.admin") || sender.hasPermission("paintball.*");
    }

    private boolean hasPaintballPermission(Player player, String permission) {
        if (hasAdmin(player)) return true;
        if (player.hasPermission(permission)) return true;
        // Dodatkowy fallback dla pluginów permisji: porównanie exact node bez względu na wielkość liter.
        return player.getEffectivePermissions().stream()
                .anyMatch(info -> info.getValue() && info.getPermission().equalsIgnoreCase(permission));
    }

    private void noPerm(CommandSender sender) { if (sender instanceof Player p) messages.send(p, "no-permission"); else sendPrefixed(sender, "console-no-permission"); }

    private void sendPrefixed(CommandSender sender, String key) {
        sender.sendMessage(TextUtil.color(messages.prefixedRaw(key)));
    }
    private void noUnknown(CommandSender sender) { if (sender instanceof Player p) messages.send(p, "unknown-command"); else sendPrefixed(sender, "console-unknown-command"); }
    private String normalize(String s) { return s.toLowerCase(Locale.ROOT).replace("ą","a").replace("ć","c").replace("ę","e").replace("ł","l").replace("ń","n").replace("ó","o").replace("ś","s").replace("ż","z").replace("ź","z"); }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return filter(List.of("start", "stop", "dolacz", "wyznaczdruzyne", "wyznaczspawndruzyny", "wyznaczarene", "wyczyscspawny", "zapiszarene", "reload"), args[0]);
        if (args.length == 2 && List.of("wyznaczdruzyne", "wyznaczspawndruzyny", "wyczyscspawny").contains(normalize(args[0]))) return filter(List.of("czerwona", "zielona", "żółta", "niebieska"), args[1]);
        return Collections.emptyList();
    }

    private List<String> filter(List<String> base, String prefix) { String p = normalize(prefix); return base.stream().filter(s -> normalize(s).startsWith(p)).toList(); }
}
