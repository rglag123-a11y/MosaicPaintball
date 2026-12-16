package pl.przekonanie.paintballplus.util;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Locale;
import java.util.Map;

public final class ItemFactory {
    private ItemFactory() {}

    public static ItemStack fromConfig(Plugin plugin, ConfigurationSection section, ItemStack fallback) {
        if (section == null) return fallback;
        Material material = Material.matchMaterial(section.getString("material", fallback.getType().name()));
        if (material == null) material = fallback.getType();
        ItemStack item = new ItemStack(material, Math.max(1, section.getInt("amount", fallback.getAmount())));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String display = section.getString("display-name", null);
            if (display != null && !display.isEmpty()) meta.displayName(TextUtil.color(display));
            meta.lore(TextUtil.colorList(section.getStringList("lore")));
            if (section.getBoolean("unbreakable", false)) meta.setUnbreakable(true);
            int cmd = section.getInt("custom-model-data", 0);
            if (cmd > 0) meta.setCustomModelData(cmd);
            if (section.getBoolean("hide-attributes", false)) {
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ENCHANTS);
            }
            ConfigurationSection enchants = section.getConfigurationSection("enchants");
            if (enchants != null) {
                for (String key : enchants.getKeys(false)) {
                    Enchantment enchantment = resolveEnchant(key);
                    if (enchantment != null) meta.addEnchant(enchantment, enchants.getInt(key), true);
                }
            }
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "paintball_item"), PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    @SuppressWarnings("deprecation")
    private static Enchantment resolveEnchant(String key) {
        if (key == null) return null;
        String normalized = key.toLowerCase(Locale.ROOT);
        NamespacedKey namespacedKey = normalized.contains(":") ? NamespacedKey.fromString(normalized) : NamespacedKey.minecraft(normalized);
        Enchantment byKey = namespacedKey == null ? null : Registry.ENCHANTMENT.get(namespacedKey);
        return byKey != null ? byKey : Enchantment.getByName(key.toUpperCase(Locale.ROOT));
    }

    public static boolean similarTypeAndMeta(ItemStack a, ItemStack b) {
        if (a == null || b == null) return false;
        ItemStack ac = a.clone();
        ItemStack bc = b.clone();
        ac.setAmount(1); bc.setAmount(1);
        if (ac.getItemMeta() instanceof Damageable dam) dam.setDamage(0);
        if (bc.getItemMeta() instanceof Damageable dam) dam.setDamage(0);
        return ac.isSimilar(bc);
    }
}
