package pl.przekonanie.paintballplus.listener;

import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.game.GameManager;
import pl.przekonanie.paintballplus.model.SelectionSession;
import pl.przekonanie.paintballplus.util.TextUtil;

import java.util.Map;

public final class SelectionListener implements Listener {
    private final PaintballPlusPlugin plugin;
    private final GameManager game;
    private final MessageManager messages;

    public SelectionListener(PaintballPlusPlugin plugin, GameManager game, MessageManager messages) {
        this.plugin = plugin;
        this.game = game;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()) return;
        String tag = item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin, "selection_wand"), PersistentDataType.STRING);
        if (tag == null) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        event.setCancelled(true);
        SelectionSession session = game.selections().get(player.getUniqueId());
        if (session == null) return;
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            session.pos1(clicked.getLocation());
            messages.send(player, "selection-pos1", Map.of("%x%", String.valueOf(clicked.getX()), "%y%", String.valueOf(clicked.getY()), "%z%", String.valueOf(clicked.getZ())));
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            session.pos2(clicked.getLocation());
            messages.send(player, "selection-pos2", Map.of("%x%", String.valueOf(clicked.getX()), "%y%", String.valueOf(clicked.getY()), "%z%", String.valueOf(clicked.getZ())));
        }
        if (session.complete()) {
            messages.send(player, "selection-complete");
        }
    }
}
