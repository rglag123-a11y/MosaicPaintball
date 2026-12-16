package pl.przekonanie.paintballplus.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.game.GameManager;
import pl.przekonanie.paintballplus.gui.TeamGuiManager;
import pl.przekonanie.paintballplus.model.GamePhase;

import java.util.Locale;

/**
 * Paper/Spigot czasem ukrywa komendy przed graczami w brigadierze/listach komend,
 * jeżeli nie mają permisji widzianej na poziomie serwera. Ten listener wymusza widoczność
 * /paintball oraz /pb dla graczy z paintball.dolacz i dodatkowo obsługuje /paintball dolacz
 * jeszcze przed standardowym dispatcherem komend. Dzięki temu gracz z paintball.dolacz nie
 * zobaczy już błędu „Unknown command”.
 */
public final class CommandAccessListener implements Listener {
    private final GameManager game;
    private final TeamGuiManager gui;
    private final MessageManager messages;

    public CommandAccessListener(GameManager game, TeamGuiManager gui, MessageManager messages) {
        this.game = game;
        this.gui = gui;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        Player player = event.getPlayer();
        if (canUsePaintball(player)) {
            event.getCommands().add("paintball");
            event.getCommands().add("pb");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreprocess(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage().trim();
        String lower = message.toLowerCase(Locale.ROOT);
        if (!lower.equals("/paintball dolacz") && !lower.equals("/pb dolacz")) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        if (!canJoin(player)) {
            messages.send(player, "no-permission");
            return;
        }
        if (game.phase() == GamePhase.WAITING) {
            messages.send(player, "game-not-started");
            return;
        }
        if (game.phase() != GamePhase.COUNTDOWN && game.phase() != GamePhase.RUNNING) {
            messages.send(player, "game-running");
            return;
        }
        gui.open(player);
    }

    private boolean canUsePaintball(Player player) {
        return canJoin(player) || hasAdmin(player) || hasExactPermission(player, "paintball.start");
    }

    private boolean canJoin(Player player) {
        return hasAdmin(player) || hasExactPermission(player, "paintball.dolacz");
    }

    private boolean hasAdmin(Player player) {
        return player.isOp() || hasExactPermission(player, "paintball.admin") || hasExactPermission(player, "paintball.*");
    }

    private boolean hasExactPermission(Player player, String permission) {
        if (player.hasPermission(permission)) return true;
        return player.getEffectivePermissions().stream()
                .anyMatch(info -> info.getValue() && info.getPermission().equalsIgnoreCase(permission));
    }
}
