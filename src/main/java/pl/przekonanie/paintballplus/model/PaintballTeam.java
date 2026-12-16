package pl.przekonanie.paintballplus.model;

import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Material;

import java.util.Locale;

public enum PaintballTeam {
    RED("red", "Czerwona", "&cCzerwona", ChatColor.RED, Color.RED, Material.RED_WOOL, "❤"),
    GREEN("green", "Zielona", "&aZielona", ChatColor.GREEN, Color.LIME, Material.GREEN_WOOL, "💚"),
    YELLOW("yellow", "Żółta", "&eŻółta", ChatColor.YELLOW, Color.YELLOW, Material.YELLOW_WOOL, "💛"),
    BLUE("blue", "Niebieska", "&9Niebieska", ChatColor.BLUE, Color.BLUE, Material.BLUE_WOOL, "💙");

    private final String id;
    private final String plainName;
    private final String coloredName;
    private final ChatColor chatColor;
    private final Color fireworkColor;
    private final Material defaultIcon;
    private final String symbol;

    PaintballTeam(String id, String plainName, String coloredName, ChatColor chatColor, Color fireworkColor, Material defaultIcon, String symbol) {
        this.id = id;
        this.plainName = plainName;
        this.coloredName = coloredName;
        this.chatColor = chatColor;
        this.fireworkColor = fireworkColor;
        this.defaultIcon = defaultIcon;
        this.symbol = symbol;
    }

    public String id() { return id; }
    public String plainName() { return plainName; }
    public String coloredName() { return coloredName; }
    public ChatColor chatColor() { return chatColor; }
    public Color fireworkColor() { return fireworkColor; }
    public Material defaultIcon() { return defaultIcon; }
    public String symbol() { return symbol; }

    public static PaintballTeam fromInput(String input) {
        if (input == null) return null;
        String normalized = input.toLowerCase(Locale.ROOT)
                .replace("ą", "a").replace("ć", "c").replace("ę", "e").replace("ł", "l")
                .replace("ń", "n").replace("ó", "o").replace("ś", "s").replace("ż", "z").replace("ź", "z");
        return switch (normalized) {
            case "red", "czerwona", "czerwony" -> RED;
            case "green", "zielona", "zielony" -> GREEN;
            case "yellow", "zolta", "zolty", "żółta", "żółty" -> YELLOW;
            case "blue", "niebieska", "niebieski" -> BLUE;
            default -> null;
        };
    }
}
