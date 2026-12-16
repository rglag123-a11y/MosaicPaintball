package pl.przekonanie.paintballplus.config;

import org.bukkit.entity.Player;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.util.TextUtil;

import java.util.List;
import java.util.Map;

public final class MessageManager {
    private final PaintballPlusPlugin plugin;

    public MessageManager(PaintballPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void reload() {
        // Wszystkie wiadomości są w config.yml w sekcji messages.*.
    }

    public String raw(String key) {
        String fromMessages = plugin.getConfig().getString("messages." + key);
        if (fromMessages != null) return fromMessages;
        String legacyRoot = plugin.getConfig().getString(key);
        return legacyRoot != null ? legacyRoot : key;
    }

    public List<String> rawList(String key) {
        return plugin.getConfig().getStringList("messages." + key);
    }

    public String prefixedRaw(String key) {
        return raw("prefix") + raw(key);
    }

    public void send(Player player, String key) {
        player.sendMessage(TextUtil.color(prefixedRaw(key)));
    }

    public void send(Player player, String key, Map<String, String> placeholders) {
        player.sendMessage(TextUtil.color(TextUtil.replace(prefixedRaw(key), placeholders)));
    }

    public String message(String key, Map<String, String> placeholders) {
        return TextUtil.replace(raw(key), placeholders);
    }
}
