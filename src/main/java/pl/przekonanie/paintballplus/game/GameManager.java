package pl.przekonanie.paintballplus.game;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.*;
import pl.przekonanie.paintballplus.PaintballPlusPlugin;
import pl.przekonanie.paintballplus.config.MessageManager;
import pl.przekonanie.paintballplus.model.*;
import pl.przekonanie.paintballplus.storage.StorageManager;
import pl.przekonanie.paintballplus.util.ItemFactory;
import pl.przekonanie.paintballplus.util.TextUtil;

import java.util.*;
import java.util.logging.Level;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

public final class GameManager {
    private static final int TEAM_MAX = 4;
    private final PaintballPlusPlugin plugin;
    private final StorageManager storage;
    private final MessageManager messages;
    private final BarrierManager barrierManager = new BarrierManager();
    private final EnumMap<PaintballTeam, LinkedHashSet<UUID>> teams = new EnumMap<>(PaintballTeam.class);
    private final Map<UUID, PaintballTeam> playerTeams = new HashMap<>();
    private final Map<UUID, Integer> lives = new HashMap<>();
    private final Map<UUID, Integer> gunAmmo = new HashMap<>();
    private final Set<UUID> reloading = new HashSet<>();
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final NamespacedKey projectileKey;
    /**
     * Druga, pamięciowa kopia ekwipunków. YAML chroni po restarcie/crashu,
     * a ta mapa chroni przed problemami z natychmiastowym odczytem/zapisem YAML w tej samej sesji.
     */
    private final Map<UUID, PlayerState> savedStates = new HashMap<>();
    private final Set<UUID> eliminated = new HashSet<>();
    private final Map<UUID, SelectionSession> selections = new HashMap<>();
    private final Map<UUID, Location> lastSafeLocations = new HashMap<>();
    private BossBar bossBar;
    private BukkitTask countdownTask, gameTask, actionTask;
    private GamePhase phase = GamePhase.WAITING;
    private int countdownRemaining;
    private int gameRemaining;
    private Scoreboard emptyScoreboard;

    public GameManager(PaintballPlusPlugin plugin, StorageManager storage, MessageManager messages) {
        this.plugin = plugin;
        this.storage = storage;
        this.messages = messages;
        this.projectileKey = new NamespacedKey(plugin, "paintball_projectile");
        Arrays.stream(PaintballTeam.values()).forEach(team -> teams.put(team, new LinkedHashSet<>()));
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager != null) emptyScoreboard = manager.getNewScoreboard();
    }

    public GamePhase phase() { return phase; }
    public boolean isActive() { return phase == GamePhase.COUNTDOWN || phase == GamePhase.RUNNING; }
    public boolean isParticipant(UUID uuid) { return playerTeams.containsKey(uuid); }
    public PaintballTeam teamOf(UUID uuid) { return playerTeams.get(uuid); }
    public int livesOf(UUID uuid) { return lives.getOrDefault(uuid, plugin.getConfig().getInt("game.lives", 2)); }
    public boolean isEliminated(UUID uuid) { return eliminated.contains(uuid); }
    public int teamSize(PaintballTeam team) { return teams.get(team).size(); }
    public int teamAlive(PaintballTeam team) { return (int) teams.get(team).stream().filter(id -> !eliminated.contains(id)).count(); }

    public boolean canJoinTeamByBalance(PaintballTeam team) {
        if (!plugin.getConfig().getBoolean("game.team-balance", true)) return true;
        if (teamSize(team) >= TEAM_MAX) return false;
        int min = Arrays.stream(PaintballTeam.values())
                .mapToInt(this::teamSize)
                .min()
                .orElse(0);
        return teamSize(team) + 1 <= min + 1;
    }

    public String teamJoinStatus(PaintballTeam team) {
        if (teamSize(team) >= TEAM_MAX) return messages.raw("status-full");
        if (!canJoinTeamByBalance(team)) return messages.raw("status-balance-deny");
        return messages.raw("status-free");
    }

    public Map<UUID, SelectionSession> selections() { return selections; }

    public boolean joinTeam(Player player, PaintballTeam team) {
        if (phase == GamePhase.WAITING) {
            messages.send(player, "game-not-started");
            return false;
        }
        if (phase != GamePhase.COUNTDOWN && phase != GamePhase.RUNNING) {
            messages.send(player, "game-running"); return false;
        }
        if (isParticipant(player.getUniqueId())) { messages.send(player, "already-joined"); return false; }
        if (teamSize(team) >= TEAM_MAX) { messages.send(player, "team-full"); playSound(player, "sounds.click-deny"); return false; }
        if (!canJoinTeamByBalance(team)) { messages.send(player, "team-balance-deny"); playSound(player, "sounds.click-deny"); return false; }
        teams.get(team).add(player.getUniqueId());
        playerTeams.put(player.getUniqueId(), team);
        lives.put(player.getUniqueId(), plugin.getConfig().getInt("game.lives", 2));
        prepareActiveJoiner(player, team);
        messages.send(player, "joined-team", Map.of("%team%", TextUtil.legacy(team.coloredName())));
        playSound(player, "sounds.join");
        if (bossBar != null) bossBar.addPlayer(player);
        if (phase == GamePhase.RUNNING) updateBoards();
        return true;
    }

    public void start(Player sender) {
        if (isActive()) { messages.send(sender, "game-running"); return; }
        if (!storage.isSetupComplete()) { messages.send(sender, "not-enough-setup"); return; }
        phase = GamePhase.COUNTDOWN;
        countdownRemaining = Math.max(1, plugin.getConfig().getInt("game.countdown", 60));
        gameRemaining = Math.max(1, plugin.getConfig().getInt("game.duration", 600));
        saveAndPreparePlayers(false);
        teleportTeamsToSpawns();
        createStartBarriers();
        createBossBar(true);
        messages.send(sender, "countdown-started");
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            updateBossBarCountdown();
            broadcastCountdownIfNeeded();
            if (countdownRemaining <= 0) {
                if (countdownTask != null) countdownTask.cancel();
                beginMatch();
                return;
            }
            countdownRemaining--;
        }, 0L, 20L);
    }

    private void saveAndPreparePlayers(boolean giveKitImmediately) {
        for (UUID uuid : new ArrayList<>(playerTeams.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;
            preparePlayerForGame(player, giveKitImmediately);
        }
    }

    private void preparePlayerForGame(Player player, boolean giveKitImmediately) {
        UUID uuid = player.getUniqueId();

        // Najważniejsze: zapisujemy ekwipunek ZANIM cokolwiek wyczyścimy.
        // Nie opieramy się wyłącznie na hasPlayerState(), bo stary/uszkodzony wpis YAML
        // mógłby spowodować, że aktualny ekwipunek nie zostałby zapisany.
        PlayerState state = savedStates.computeIfAbsent(uuid, id -> PlayerState.capture(player));
        storage.savePlayerState(uuid, state);

        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        new ArrayList<>(player.getActivePotionEffects()).forEach(effect -> player.removePotionEffect(effect.getType()));
        player.setGameMode(GameMode.ADVENTURE);
        if (giveKitImmediately) giveGameItems(player);
        player.updateInventory();
    }

    private void prepareActiveJoiner(Player player, PaintballTeam team) {
        preparePlayerForGame(player, phase == GamePhase.RUNNING);
        List<Location> spawns = storage.getSpawns(team);
        if (!spawns.isEmpty()) {
            int index = Math.max(0, teamSize(team) - 1) % spawns.size();
            player.teleport(spawns.get(index));
            lastSafeLocations.put(player.getUniqueId(), player.getLocation());
        }
    }

    private void teleportTeamsToSpawns() {
        for (PaintballTeam team : PaintballTeam.values()) {
            List<Location> spawns = new ArrayList<>(storage.getSpawns(team));
            Collections.shuffle(spawns);
            int i = 0;
            for (UUID uuid : teams.get(team)) {
                Player player = Bukkit.getPlayer(uuid);
                if (player == null) continue;
                player.teleport(spawns.get(i++ % spawns.size()));
                lastSafeLocations.put(uuid, player.getLocation());
            }
        }
    }

    private void createStartBarriers() {
        for (PaintballTeam team : PaintballTeam.values()) {
            Cuboid zone = storage.getTeamZone(team);
            if (zone != null) barrierManager.createShell(zone);
        }
    }

    private void beginMatch() {
        if (playerTeams.isEmpty()) {
            stop(true, "no_players");
            return;
        }
        phase = GamePhase.RUNNING;
        barrierManager.clear();
        removeBossBar();
        createBossBar(false);
        forEachParticipant(player -> {
            giveGameItems(player);
            player.sendMessage(TextUtil.color(messages.prefixedRaw("game-started")));
            playSound(player, "sounds.start");
        });
        updateBoards();
        startLoopTasks();
    }

    private void startLoopTasks() {
        gameTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            updateBossBarGame();
            updateBoards();
            if (gameRemaining <= 0) {
                finishByTime();
                return;
            }
            gameRemaining--;
        }, 0L, 20L);
        actionTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (phase != GamePhase.RUNNING) return;
            forEachParticipant(player -> {
                PaintballTeam team = teamOf(player.getUniqueId());
                player.sendActionBar(TextUtil.color(TextUtil.replace(plugin.getConfig().getString("actionbar.message", ""), placeholders(player))));
            });
        }, 0L, 20L);
    }

    public void stop(boolean restore, String reason) {
        if (phase == GamePhase.WAITING && playerTeams.isEmpty()) return;
        phase = GamePhase.ENDING;
        cancelTasks();
        removeBossBar();
        barrierManager.clear();
        if (restore) restoreAllPlayers();
        resetGameData();
        phase = GamePhase.WAITING;
    }

    public void stopByCommand(Player sender) {
        if (!isActive() && playerTeams.isEmpty()) { messages.send(sender, "game-not-running"); return; }
        stop(true, "command");
        messages.send(sender, "game-stopped");
    }

    public void handleArrowHit(Player shooter, Player victim) {
        if (phase != GamePhase.RUNNING || !isParticipant(victim.getUniqueId()) || eliminated.contains(victim.getUniqueId())) return;
        if (shooter == null || !isParticipant(shooter.getUniqueId()) || eliminated.contains(shooter.getUniqueId())) return;
        PaintballTeam shooterTeam = teamOf(shooter.getUniqueId());
        PaintballTeam victimTeam = teamOf(victim.getUniqueId());
        if (shooterTeam == victimTeam && !plugin.getConfig().getBoolean("game.friendly-fire", false)) return;
        int newLives = livesOf(victim.getUniqueId()) - 1;
        lives.put(victim.getUniqueId(), newLives);
        playSound(victim, "sounds.hit");
        if (newLives > 0) {
            victim.sendActionBar(TextUtil.color(messages.raw("player-hit-one-life")));
        } else {
            eliminate(victim);
        }
        updateBoards();
    }

    private void eliminate(Player player) {
        eliminated.add(player.getUniqueId());
        player.setGameMode(GameMode.SPECTATOR);
        messages.send(player, "player-eliminated");
        playSound(player, "sounds.eliminated");
        Bukkit.broadcast(TextUtil.color(TextUtil.replace(messages.prefixedRaw("player-eliminated-broadcast"), Map.of("%player%", player.getName()))));
        PaintballTeam team = teamOf(player.getUniqueId());
        if (teamAlive(team) <= 0) {
            Bukkit.broadcast(TextUtil.color(TextUtil.replace(messages.prefixedRaw("team-eliminated"), Map.of("%team%", TextUtil.legacy(team.coloredName())))));
        }
        checkWinner();
    }

    private void checkWinner() {
        List<PaintballTeam> activeTeams = Arrays.stream(PaintballTeam.values()).filter(t -> teamAlive(t) > 0).toList();
        if (activeTeams.size() == 1) finishWithWinner(activeTeams.get(0));
    }

    private void finishByTime() {
        int maxAlive = Arrays.stream(PaintballTeam.values()).mapToInt(this::teamAlive).max().orElse(0);
        List<PaintballTeam> winners = Arrays.stream(PaintballTeam.values()).filter(t -> teamAlive(t) == maxAlive && teamSize(t) > 0).toList();
        if (winners.size() == 1) finishWithWinner(winners.get(0)); else finishDraw();
    }

    private void finishWithWinner(PaintballTeam winner) {
        phase = GamePhase.ENDING;
        cancelTasks();
        removeBossBar();

        // Snapshot zwycięzców MUSI być zrobiony przed stop(), bo stop() resetuje dane gry.
        List<UUID> winnerIds = new ArrayList<>(teams.get(winner));

        for (UUID uuid : winnerIds) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;
            player.showTitle(net.kyori.adventure.title.Title.title(TextUtil.color(messages.raw("winner-title")), TextUtil.color(TextUtil.replace(messages.raw("winner-subtitle"), Map.of("%team%", TextUtil.legacy(winner.coloredName()))))));
            spawnFireworks(player, winner);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Najpierw przywróć dokładne EQ, zbroję, XP, efekty i teleportuj na spawn końcowy.
            stop(true, "winner");

            // Dopiero po restore wykonaj nagrody, żeby komendy typu /give nie zostały nadpisane przez przywracanie EQ.
            int rewardDelay = Math.max(0, plugin.getConfig().getInt("rewards.delay-after-restore-ticks", 20));
            Bukkit.getScheduler().runTaskLater(plugin, () -> runRewardsForWinners(winnerIds, winner), rewardDelay);
        }, 100L);
    }

    private void finishDraw() {
        phase = GamePhase.ENDING;
        cancelTasks();
        removeBossBar();
        forEachParticipant(player -> player.showTitle(net.kyori.adventure.title.Title.title(TextUtil.color(messages.raw("draw-title")), TextUtil.color(messages.raw("draw-subtitle")))));
        Bukkit.getScheduler().runTaskLater(plugin, () -> stop(true, "draw"), 80L);
    }

    private void runRewardsForWinners(Collection<UUID> winnerIds, PaintballTeam team) {
        if (!plugin.getConfig().getBoolean("rewards.enabled", true)) return;
        for (UUID uuid : winnerIds) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;
            runRewards(player, team);
        }
    }

    private void runRewards(Player player, PaintballTeam team) {
        if (!plugin.getConfig().getBoolean("rewards.enabled", true)) return;
        for (String command : plugin.getConfig().getStringList("rewards.commands")) {
            String cmd = command.replace("%player%", player.getName()).replace("%team%", team.plainName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }
    }

    private void spawnFireworks(Player player, PaintballTeam team) {
        if (!plugin.getConfig().getBoolean("fireworks.enabled", true)) return;
        int amount = Math.max(1, plugin.getConfig().getInt("fireworks.amount-per-player", 3));
        for (int i = 0; i < amount; i++) {
            Firework fw = player.getWorld().spawn(player.getLocation(), Firework.class);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().withColor(team.fireworkColor()).with(FireworkEffect.Type.BALL_LARGE).trail(true).flicker(true).build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        }
    }

    public void restoreAllPlayers() {
        Set<UUID> ids = new HashSet<>(storage.savedPlayerIds());
        ids.addAll(savedStates.keySet());
        ids.addAll(playerTeams.keySet());
        for (UUID uuid : ids) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) continue;
            restorePlayer(player, true);
        }
    }

    public void restorePlayer(Player player, boolean removeSaved) {
        UUID uuid = player.getUniqueId();
        PlayerState state = savedStates.get(uuid);
        if (state == null) state = storage.loadPlayerState(uuid);
        if (state == null) return;

        try {
            String option = plugin.getConfig().getString("game.teleport-after-end", "CUSTOM_LOCATION").toUpperCase(Locale.ROOT);
            state.restore(player, option.equals("PREVIOUS_LOCATION"), option.equals("WORLD_SPAWN"));
            if (option.equals("CUSTOM_LOCATION")) teleportToConfiguredEndLocation(player);
            if (removeSaved) {
                storage.removePlayerState(uuid);
                savedStates.remove(uuid);
            }
            if (emptyScoreboard != null) player.setScoreboard(emptyScoreboard);
            messages.send(player, "inventory-restored");
        } catch (Exception exception) {
            // NIE usuwamy backupu, jeżeli restore się wywali. Dzięki temu admin może zrestartować
            // serwer albo gracz może wejść ponownie, a plugin dalej będzie miał kopię w inventories.yml.
            plugin.getLogger().log(Level.SEVERE, plugin.getConfig().getString("logs.restore-failed", "").replace("%player%", player.getName()), exception);
            messages.send(player, "restore-failed");
        }
    }

    private void teleportToConfiguredEndLocation(Player player) {
        String worldName = plugin.getConfig().getString("game.end-teleport.world", "sv2");
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning(plugin.getConfig().getString("logs.end-world-not-found", "").replace("%world%", worldName));
            player.teleport(player.getWorld().getSpawnLocation());
            return;
        }
        double x = plugin.getConfig().getDouble("game.end-teleport.x", -290.0);
        double y = plugin.getConfig().getDouble("game.end-teleport.y", 73.0);
        double z = plugin.getConfig().getDouble("game.end-teleport.z", -1143.0);
        float yaw = (float) plugin.getConfig().getDouble("game.end-teleport.yaw", 0.0);
        float pitch = (float) plugin.getConfig().getDouble("game.end-teleport.pitch", 0.0);
        player.teleport(new Location(world, x, y, z, yaw, pitch));
    }

    public void recoverOnlinePlayersIfNeeded() {
        for (UUID uuid : storage.savedPlayerIds()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) restorePlayer(player, true);
        }
    }

    public void shutdownSafely() {
        cancelTasks(); removeBossBar(); barrierManager.clear(); selections.clear();
        // Nie czyścimy inventories.yml, aby ekwipunki były bezpieczne po restarcie/crashu.
    }

    private void resetGameData() {
        teams.values().forEach(Set::clear);
        playerTeams.clear(); lives.clear(); gunAmmo.clear(); reloading.clear(); lastShot.clear(); eliminated.clear(); lastSafeLocations.clear();
        forEachOnlinePaintballScoreboardsReset();
    }

    private void forEachOnlinePaintballScoreboardsReset() {
        if (emptyScoreboard == null) return;
        Bukkit.getOnlinePlayers().forEach(p -> p.setScoreboard(emptyScoreboard));
    }

    private void cancelTasks() {
        if (countdownTask != null) countdownTask.cancel();
        if (gameTask != null) gameTask.cancel();
        if (actionTask != null) actionTask.cancel();
        countdownTask = null; gameTask = null; actionTask = null;
    }

    private void createBossBar(boolean countdown) {
        if (!plugin.getConfig().getBoolean(countdown ? "bossbar.countdown.enabled" : "bossbar.game.enabled", true)) return;
        String path = countdown ? "bossbar.countdown" : "bossbar.game";
        BarColor color = parseEnum(BarColor.class, plugin.getConfig().getString(path + ".color"), countdown ? BarColor.RED : BarColor.BLUE);
        BarStyle style = parseEnum(BarStyle.class, plugin.getConfig().getString(path + ".style"), BarStyle.SOLID);
        bossBar = Bukkit.createBossBar("", color, style);
        forEachParticipant(bossBar::addPlayer);
    }

    private void broadcastCountdownIfNeeded() {
        if (!plugin.getConfig().getBoolean("game.countdown-broadcast.enabled", true)) return;
        if (!plugin.getConfig().getIntegerList("game.countdown-broadcast.times").contains(countdownRemaining)) return;
        Bukkit.broadcast(TextUtil.color(TextUtil.replace(messages.prefixedRaw("countdown-broadcast"), Map.of("%time%", String.valueOf(countdownRemaining)))));
    }

    private void updateBossBarCountdown() {
        if (bossBar == null) return;
        bossBar.setTitle(TextUtil.legacy(TextUtil.replace(plugin.getConfig().getString("bossbar.countdown.title"), Map.of("%time%", String.valueOf(countdownRemaining)))));
        int total = Math.max(1, plugin.getConfig().getInt("game.countdown", 60));
        bossBar.setProgress(Math.max(0.0, Math.min(1.0, countdownRemaining / (double) total)));
    }

    private void updateBossBarGame() {
        if (bossBar == null) return;
        bossBar.setTitle(TextUtil.legacy(TextUtil.replace(plugin.getConfig().getString("bossbar.game.title"), Map.of("%time%", TextUtil.formatTime(gameRemaining), "%teams%", String.valueOf(activeTeamCount())))));
        int total = Math.max(1, plugin.getConfig().getInt("game.duration", 600));
        bossBar.setProgress(Math.max(0.0, Math.min(1.0, gameRemaining / (double) total)));
    }

    private void removeBossBar() {
        if (bossBar != null) { bossBar.removeAll(); bossBar = null; }
    }

    private int activeTeamCount() { return (int) Arrays.stream(PaintballTeam.values()).filter(t -> teamAlive(t) > 0).count(); }

    public void updateBoards() {
        if (!plugin.getConfig().getBoolean("scoreboard.enabled", true)) return;
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) return;
        forEachParticipant(player -> {
            Scoreboard board = manager.getNewScoreboard();
            Objective obj = board.registerNewObjective("pbp", Criteria.DUMMY, TextUtil.color(plugin.getConfig().getString("scoreboard.title", "")));
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
            int score = lines.size();
            Set<String> used = new HashSet<>();
            for (String line : lines) {
                String text = TextUtil.legacy(TextUtil.replace(line, placeholders(player)));
                while (used.contains(text)) text += "§r";
                used.add(text);
                obj.getScore(text).setScore(score--);
            }
            player.setScoreboard(board);
        });
    }

    public Map<String, String> placeholders(Player player) {
        PaintballTeam team = teamOf(player.getUniqueId());
        return Map.ofEntries(
                Map.entry("%red_alive%", String.valueOf(teamAlive(PaintballTeam.RED))),
                Map.entry("%green_alive%", String.valueOf(teamAlive(PaintballTeam.GREEN))),
                Map.entry("%yellow_alive%", String.valueOf(teamAlive(PaintballTeam.YELLOW))),
                Map.entry("%blue_alive%", String.valueOf(teamAlive(PaintballTeam.BLUE))),
                Map.entry("%red_players%", String.valueOf(teamSize(PaintballTeam.RED))),
                Map.entry("%green_players%", String.valueOf(teamSize(PaintballTeam.GREEN))),
                Map.entry("%yellow_players%", String.valueOf(teamSize(PaintballTeam.YELLOW))),
                Map.entry("%blue_players%", String.valueOf(teamSize(PaintballTeam.BLUE))),
                Map.entry("%time%", TextUtil.formatTime(gameRemaining)),
                Map.entry("%lives%", String.valueOf(livesOf(player.getUniqueId()))),
                Map.entry("%ammo%", String.valueOf(ammoOf(player))),
                Map.entry("%magazine%", String.valueOf(magazineSize())),
                Map.entry("%team%", team == null ? "-" : TextUtil.legacy(team.coloredName())),
                Map.entry("%players%", team == null ? "0" : String.valueOf(teamSize(team))),
                Map.entry("%status%", team == null ? "" : teamJoinStatus(team))
        );
    }

    private void giveGameItems(Player player) {
        ItemStack weapon = ItemFactory.fromConfig(plugin, plugin.getConfig().getConfigurationSection("items.weapon"), new ItemStack(Material.BOW, 1));
        ItemStack ammo = ItemFactory.fromConfig(plugin, plugin.getConfig().getConfigurationSection("items.ammo"), new ItemStack(Material.ARROW, 64));
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        player.getInventory().addItem(weapon);
        if (!plugin.getConfig().getBoolean("paintball-gun.enabled", true)) player.getInventory().addItem(ammo);
        gunAmmo.put(player.getUniqueId(), magazineSize());
        player.updateInventory();
    }

    public boolean isPaintballGun(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        if (item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(new NamespacedKey(plugin, "paintball_item"), PersistentDataType.BYTE)) return true;
        if (!plugin.getConfig().getBoolean("paintball-gun.match.enabled", true)) return false;
        Material material = Material.matchMaterial(plugin.getConfig().getString("paintball-gun.match.material", ""));
        if (material != null && item.getType() != material) return false;
        ItemMeta meta = item.getItemMeta();
        int cmd = plugin.getConfig().getInt("paintball-gun.match.custom-model-data", 0);
        if (cmd > 0 && (meta == null || !meta.hasCustomModelData() || meta.getCustomModelData() != cmd)) return false;
        String contains = plugin.getConfig().getString("paintball-gun.match.display-name-contains", "");
        if (contains != null && !contains.isBlank()) {
            String plain = meta == null || !meta.hasDisplayName() ? "" : org.bukkit.ChatColor.stripColor(meta.getDisplayName());
            if (!plain.toLowerCase(Locale.ROOT).contains(contains.toLowerCase(Locale.ROOT))) return false;
        }
        return true;
    }

    public int ammoOf(Player player) { return gunAmmo.getOrDefault(player.getUniqueId(), magazineSize()); }
    public int magazineSize() { return Math.max(1, plugin.getConfig().getInt("paintball-gun.magazine-size", 20)); }

    public void shootGun(Player player) {
        if (!plugin.getConfig().getBoolean("paintball-gun.enabled", true)) return;
        if (phase != GamePhase.RUNNING || !isParticipant(player.getUniqueId()) || eliminated.contains(player.getUniqueId())) return;
        if (reloading.contains(player.getUniqueId())) return;
        long now = System.currentTimeMillis();
        long cooldown = Math.max(0, plugin.getConfig().getLong("paintball-gun.shot-cooldown-ticks", 5)) * 50L;
        long elapsed = now - lastShot.getOrDefault(player.getUniqueId(), 0L);
        if (elapsed < cooldown) {
            String remaining = String.format(Locale.US, "%.1f", Math.max(0.0, (cooldown - elapsed) / 1000.0));
            gunActionBar(player, "cooldown", Map.of("%cooldown%", remaining));
            messages.send(player, "gun-shot-cooldown", Map.of("%cooldown%", remaining));
            return;
        }
        int ammo = ammoOf(player);
        if (ammo <= 0) {
            messages.send(player, "gun-empty");
            gunActionBar(player, "empty", Map.of());
            playSound(player, "paintball-gun.sounds.empty");
            return;
        }
        lastShot.put(player.getUniqueId(), now);
        gunAmmo.put(player.getUniqueId(), ammo - 1);
        Snowball ball = player.launchProjectile(Snowball.class);
        ball.setVelocity(player.getEyeLocation().getDirection().normalize().multiply(plugin.getConfig().getDouble("paintball-gun.projectile-speed", 1.8)));
        ball.setGravity(plugin.getConfig().getBoolean("paintball-gun.projectile-gravity", true));
        ball.getPersistentDataContainer().set(projectileKey, PersistentDataType.STRING, player.getUniqueId().toString());
        startProjectileTrail(ball);
        playSound(player, "paintball-gun.sounds.shoot");
        gunActionBar(player, "shot", Map.of());
    }

    public void reloadGun(Player player) {
        if (!plugin.getConfig().getBoolean("paintball-gun.enabled", true)) return;
        if (phase != GamePhase.RUNNING || !isParticipant(player.getUniqueId()) || eliminated.contains(player.getUniqueId())) return;
        if (ammoOf(player) >= magazineSize()) { messages.send(player, "gun-reload-already-full"); return; }
        if (!reloading.add(player.getUniqueId())) { messages.send(player, "gun-reload-already"); return; }
        messages.send(player, "gun-reload-start");
        gunActionBar(player, "reload-start", Map.of());
        playSound(player, "paintball-gun.sounds.reload-start");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            reloading.remove(player.getUniqueId());
            if (phase != GamePhase.RUNNING || !isParticipant(player.getUniqueId()) || eliminated.contains(player.getUniqueId())) return;
            gunAmmo.put(player.getUniqueId(), magazineSize());
            messages.send(player, "gun-reload-finish", Map.of("%ammo%", String.valueOf(magazineSize()), "%magazine%", String.valueOf(magazineSize())));
            gunActionBar(player, "reload-finish", Map.of());
            playSound(player, "paintball-gun.sounds.reload-finish");
        }, Math.max(0L, plugin.getConfig().getLong("paintball-gun.reload-time-ticks", 40L)));
    }

    private void gunActionBar(Player player, String key, Map<String, String> extra) {
        if (!plugin.getConfig().getBoolean("paintball-gun.actionbar.enabled", true)) return;
        Map<String, String> placeholders = new HashMap<>(placeholders(player));
        placeholders.putAll(extra);
        player.sendActionBar(TextUtil.color(TextUtil.replace(plugin.getConfig().getString("paintball-gun.actionbar." + key, ""), placeholders)));
    }

    public boolean isPaintballProjectile(Projectile projectile) {
        return projectile != null && projectile.getPersistentDataContainer().has(projectileKey, PersistentDataType.STRING);
    }

    public void handlePaintballProjectileHit(Player shooter, Player victim, Projectile projectile) {
        if (!isPaintballProjectile(projectile)) return;
        projectile.getPersistentDataContainer().remove(projectileKey);
        handleArrowHit(shooter, victim);
        projectile.remove();
    }

    private void startProjectileTrail(Projectile projectile) {
        int ticks = Math.max(1, plugin.getConfig().getInt("paintball-gun.projectile-trail-ticks", 80));
        Particle particle;
        try { particle = Particle.valueOf(plugin.getConfig().getString("paintball-gun.projectile-particle", "SNOWFLAKE")); }
        catch (Exception ex) { particle = Particle.SNOWFLAKE; }
        Particle finalParticle = particle;
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (projectile.isDead() || !projectile.isValid()) return;
            projectile.getWorld().spawnParticle(finalParticle, projectile.getLocation(), plugin.getConfig().getInt("paintball-gun.projectile-particle-count", 8), plugin.getConfig().getDouble("paintball-gun.projectile-particle-radius", 0.15), plugin.getConfig().getDouble("paintball-gun.projectile-particle-radius", 0.15), plugin.getConfig().getDouble("paintball-gun.projectile-particle-radius", 0.15), 0.0);
        }, 0L, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, task::cancel, ticks);
    }

    public void removePaintballItems(Player player) {
        // Pełny restore nadpisuje ekwipunek; metoda zostaje dla dalszej rozbudowy.
    }

    public void handleArenaMove(Player player, Location to) {
        // Na życzenie: podczas właściwej gry gracze mogą swobodnie wychodzić poza arenę.
        // Bariera i blokada ruchu zostają tylko na czas odliczania w strefach startowych.
        if (phase == GamePhase.RUNNING && to != null && isParticipant(player.getUniqueId())) {
            lastSafeLocations.put(player.getUniqueId(), to.clone());
        }
    }

    public boolean isInsideOwnStartZone(Player player, Location to) {
        PaintballTeam team = teamOf(player.getUniqueId());
        if (team == null) return true;
        Cuboid zone = storage.getTeamZone(team);
        return zone == null || zone.contains(to);
    }

    public void onQuit(Player player) {
        if (!isParticipant(player.getUniqueId())) return;
        if (phase == GamePhase.RUNNING || phase == GamePhase.COUNTDOWN) {
            eliminated.add(player.getUniqueId());
            checkWinner();
        }
    }

    public void reloadRuntimeSettings() { if (phase == GamePhase.RUNNING) updateBoards(); }

    private void forEachParticipant(java.util.function.Consumer<Player> action) {
        new ArrayList<>(playerTeams.keySet()).forEach(uuid -> {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) action.accept(p);
        });
    }

    public List<String> teamSuggestions() {
        return Arrays.stream(PaintballTeam.values()).map(PaintballTeam::plainName).collect(Collectors.toList());
    }

    public void playSound(Player player, String path) {
        if (!plugin.getConfig().getBoolean("sounds.enabled", true)) return;
        String name = plugin.getConfig().getString(path, null);
        if (name == null || name.isBlank()) return;
        try { player.playSound(player.getLocation(), Sound.valueOf(name), 1f, 1f); } catch (IllegalArgumentException ignored) {}
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> clazz, String value, E fallback) {
        try { return value == null ? fallback : Enum.valueOf(clazz, value.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException ex) { return fallback; }
    }
}
