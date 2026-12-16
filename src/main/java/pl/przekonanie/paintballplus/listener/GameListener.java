package pl.przekonanie.paintballplus.listener;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.game.GameManager;
import pl.przekonanie.paintballplus.model.GamePhase;

public final class GameListener implements Listener {
    private final PaintballPlusPlugin plugin;
    private final GameManager game;
    private final MessageManager messages;

    public GameListener(PaintballPlusPlugin plugin, GameManager game, MessageManager messages) {
        this.plugin = plugin; this.game = game; this.messages = messages;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!game.isParticipant(event.getPlayer().getUniqueId())) return;
        if (event.getTo() == null) return;
        if (game.phase() == GamePhase.COUNTDOWN && !game.isInsideOwnStartZone(event.getPlayer(), event.getTo())) {
            event.setCancelled(true);
            return;
        }
        game.handleArenaMove(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!game.isParticipant(player.getUniqueId())) return;
        if (event instanceof EntityDamageByEntityEvent) return;
        // Jedynym sposobem utraty paintballowego życia jest trafienie strzałą.
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!game.isParticipant(victim.getUniqueId())) return;
        event.setCancelled(true);
        if (event.getDamager() instanceof Arrow arrow && arrow.getShooter() instanceof Player shooter) {
            game.handleArrowHit(shooter, victim);
            arrow.remove();
            return;
        }
        if (event.getDamager() instanceof Snowball snowball && snowball.getShooter() instanceof Player shooter) {
            game.handlePaintballProjectileHit(shooter, victim, snowball);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball snowball)) return;
        if (!(event.getHitEntity() instanceof Player victim)) return;
        if (!(snowball.getShooter() instanceof Player shooter)) return;
        game.handlePaintballProjectileHit(shooter, victim, snowball);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Player player && game.isParticipant(player.getUniqueId())) {
            if (game.phase() != GamePhase.RUNNING || game.isEliminated(player.getUniqueId())) {
                event.setCancelled(true);
                return;
            }
            // Bypass regionów/flag blokujących łuk/pistolet: uczestnik paintballa może strzelać,
            // a obrażenia HP i tak są anulowane niżej — zabieramy tylko życia paintballowe.
            event.setCancelled(false);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (game.isParticipant(event.getPlayer().getUniqueId()) && game.phase() == GamePhase.RUNNING) event.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && game.isParticipant(player.getUniqueId()) && game.phase() == GamePhase.RUNNING) event.setCancelled(true);
    }

    @EventHandler
    public void onCraft(CraftItemEvent event) {
        if (event.getWhoClicked() instanceof Player player && game.isParticipant(player.getUniqueId()) && game.phase() == GamePhase.RUNNING) event.setCancelled(true);
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && game.isParticipant(player.getUniqueId()) && game.phase() == GamePhase.RUNNING) {
            // Pozwalamy tylko na własny ekwipunek; skrzynki, enderchesty itp. są blokowane.
            switch (event.getInventory().getType()) {
                case CHEST, BARREL, ENDER_CHEST, SHULKER_BOX, HOPPER, DISPENSER, DROPPER, FURNACE, BLAST_FURNACE, SMOKER -> event.setCancelled(true);
                default -> { }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!game.isParticipant(player.getUniqueId()) || game.phase() != GamePhase.RUNNING) return;
        ItemStack item = event.getItem();
        if (item == null) return;
        Material type = item.getType();
        if (game.isPaintballGun(item) && !game.isEliminated(player.getUniqueId())) {
            // PPM = strzał, LPM = przeładowanie.
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                game.shootGun(player);
                return;
            }
            if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
                event.setCancelled(true);
                game.reloadGun(player);
                return;
            }
        }
        if ((type == Material.BOW || type == Material.CROSSBOW)
                && (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK)
                && !game.isEliminated(player.getUniqueId())) {
            // Odblokowuje użycie łuku w regionach, które cancelują interact.
            event.setCancelled(false);
        }
        if (type == Material.ENDER_PEARL || type == Material.TOTEM_OF_UNDYING || type.isEdible()) {
            event.setCancelled(true);
        }
        if ((event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.LEFT_CLICK_BLOCK) && event.getClickedBlock() != null) {
            Material clicked = event.getClickedBlock().getType();
            if (clicked.name().contains("CHEST") || clicked == Material.BARREL || clicked == Material.HOPPER) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onConsume(PlayerItemConsumeEvent event) {
        if (game.isParticipant(event.getPlayer().getUniqueId()) && game.phase() == GamePhase.RUNNING) event.setCancelled(true);
    }

    @EventHandler
    public void onTotem(EntityResurrectEvent event) {
        if (event.getEntity() instanceof Player player && game.isParticipant(player.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && game.isParticipant(player.getUniqueId()) && game.phase() == GamePhase.RUNNING) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        game.onQuit(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!game.isActive() && plugin.storage().hasPlayerState(event.getPlayer().getUniqueId())) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> game.restorePlayer(event.getPlayer(), true), 20L);
        }
    }
}
