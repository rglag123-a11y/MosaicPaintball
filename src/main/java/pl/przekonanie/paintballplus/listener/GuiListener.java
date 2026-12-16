package pl.przekonanie.paintballplus.listener;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import pl.przekonanie.paintballplus.gui.TeamGuiManager;

public final class GuiListener implements Listener {
    private final TeamGuiManager gui;

    public GuiListener(TeamGuiManager gui) { this.gui = gui; }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        String title = LegacyComponentSerializer.legacySection().serialize(event.getView().title());
        if (!gui.isTeamGui(title)) return;
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player player) gui.handleClick(player, event.getRawSlot());
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        String title = LegacyComponentSerializer.legacySection().serialize(event.getView().title());
        if (gui.isTeamGui(title)) event.setCancelled(true);
    }
}
