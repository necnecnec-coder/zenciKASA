package app.zencii.kasa;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public final class KasaPlugin extends JavaPlugin implements Listener, TabExecutor {

    private record Activity(Location location, long since) {}

    private final Map<UUID, Consumer<String>> prompts = new ConcurrentHashMap<>();
    private final Map<UUID, Activity> activity = new HashMap<>();
    private LocalDate today = LocalDate.now();

    private Crates crates;
    private Data data;
    private Holograms holograms;
    private Openings openings;
    private PlayerMenus menus;
    private AdminMenus admin;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        crates = new Crates(this);
        data = new Data(this);
        holograms = new Holograms(this);
        openings = new Openings(this);
        menus = new PlayerMenus(this);
        admin = new AdminMenus(this);

        for (String name : getDescription().getCommands().keySet()) {
            getCommand(name).setExecutor(this);
            getCommand(name).setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new Blocks(this), this);

        holograms.clear();
        var scheduler = getServer().getScheduler();
        scheduler.runTaskTimer(this, holograms::update, 20L, 10L);
        scheduler.runTaskTimer(this, this::everySecond, 20L, 20L);
        scheduler.runTaskTimer(this, data::save, 600L, 600L);
    }

    @Override
    public void onDisable() {
        if (openings != null) openings.finishAll();
        for (Player player : getServer().getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Gui) player.closeInventory();
        }
        if (holograms != null) holograms.clear();
        if (data != null) data.save();
    }

    Crates crates() { return crates; }
    Data data() { return data; }
    Openings openings() { return openings; }
    PlayerMenus menus() { return menus; }
    AdminMenus admin() { return admin; }

    Economy economy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return null;
        var provider = Bukkit.getServicesManager().getRegistration(Economy.class);
        return provider == null ? null : provider.getProvider();
    }

    void send(CommandSender to, String mini, TagResolver... resolvers) {
        to.sendMessage(Gui.MM.deserialize(getConfig().getString("prefix", ""))
                .append(Gui.MM.deserialize(mini, resolvers)));
    }

    void message(Player to, String key, TagResolver... resolvers) {
        send(to, getConfig().getString("mesajlar." + key, key), resolvers);
    }

    static TagResolver crateName(Crate crate) {
        return Placeholder.component("kasa", Gui.MM.deserialize(crate.name));
    }

    static TagResolver value(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    void giveKeys(OfflinePlayer target, Crate crate, int amount) {
        data.addKeys(target.getUniqueId(), crate.id, amount);
        Player online = target.getPlayer();
        if (online != null && amount > 0) message(online, "anahtar-geldi", crateName(crate), value("adet", amount));
    }

    // ---- Gunluk odul ----
    void claimDaily(Player player) {
        UUID id = player.getUniqueId();
        if (!data.dailyReady(id)) {
            Duration left = Duration.between(LocalDateTime.now(), LocalDate.now().plusDays(1).atStartOfDay());
            message(player, "gunluk-bekle", value("s", left.toHours()), value("d", left.toMinutesPart()));
            return;
        }
        List<Crate> daily = crates.all().stream()
                .filter(c -> c.enabled && c.mode == Crate.Mode.GUNLUK).toList();
        if (daily.isEmpty()) {
            send(player, "<red>Su an gunluk kasa yok.");
            return;
        }
        data.claimDaily(id);
        // LuckPerms: zencii.kasa.ekstra.N gunluk odule N anahtar ekler (en fazla 5)
        int extra = 0;
        for (int n = 1; n <= 5; n++) {
            if (player.isPermissionSet("zencii.kasa.ekstra." + n) && player.hasPermission("zencii.kasa.ekstra." + n)) {
                extra = n;
            }
        }
        for (Crate crate : daily) {
            data.addKeys(id, crate.id, 1 + extra);
            message(player, "gunluk-alindi", crateName(crate), value("adet", 1 + extra));
        }
        data.save();
    }

    private void everySecond() {
        long now = System.currentTimeMillis();
        long afk = getConfig().getLong("afk-dakika", 5) * 60_000;
        boolean newDay = !LocalDate.now().equals(today);
        if (newDay) today = LocalDate.now();

        for (Player player : getServer().getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (newDay && player.hasPermission("zencii.kasa.use")) message(player, "gunluk-hazir");

            Location location = player.getLocation();
            Activity last = activity.get(id);
            if (last == null || !last.location().equals(location)) {
                activity.put(id, new Activity(location, now));
            } else if (afk > 0 && now - last.since() > afk) {
                continue;
            }
            if (!player.hasPermission("zencii.kasa.use")) continue;
            for (Crate crate : crates.all()) {
                if (!crate.enabled || (crate.mode != Crate.Mode.SADAKAT && crate.mode != Crate.Mode.SAATLIK)) continue;
                long progress = data.progress(id, crate.id) + 1;
                int claimed = data.claimed(id, crate.id);
                if (progress >= crate.intervalSeconds(claimed)) {
                    data.progress(id, crate.id, 0);
                    data.claimed(id, crate.id, claimed + 1);
                    data.addKeys(id, crate.id, 1);
                    data.save();
                    message(player, "sadik", crateName(crate));
                    player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1f);
                } else {
                    data.progress(id, crate.id, progress);
                }
            }
        }
    }

    // ---- Olaylar ----
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // Diger giris mesajlarinin altinda gorunsun diye 3 saniye sonra
        getServer().getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline() || !player.hasPermission("zencii.kasa.use")) return;
            UUID id = player.getUniqueId();
            if (!data.known(id)) {
                data.remember(id);
                claimDaily(player);
            } else if (data.dailyReady(id)) {
                message(player, "gunluk-hazir");
            }
        }, 60L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        openings.finish(player);
        activity.remove(player.getUniqueId());
        prompts.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Gui gui)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ClickType type = event.getClick();
        if (!type.isLeftClick() && !type.isRightClick()) return;
        int slot = event.getRawSlot();
        var current = event.getCurrentItem() == null ? null : event.getCurrentItem().clone();
        getServer().getScheduler().runTask(this, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == gui) {
                gui.click(player, slot, type, current);
            }
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Gui) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Gui gui && event.getPlayer() instanceof Player player) {
            gui.onClose(player);
        }
    }

    // ---- Sohbetten cevap alma ----
    void prompt(Player player, String question, Consumer<String> answer) {
        player.closeInventory();
        prompts.put(player.getUniqueId(), answer);
        send(player, "<yellow>" + question + " <gray>(vazgecmek icin: iptal)");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Consumer<String> answer = prompts.remove(event.getPlayer().getUniqueId());
        if (answer == null) return;
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Player player = event.getPlayer();
        getServer().getScheduler().runTask(this, () -> {
            if (!player.isOnline() || !player.hasPermission("zencii.kasa.admin")) return;
            if (text.equalsIgnoreCase("iptal")) admin.main(player);
            else answer.accept(text);
        });
    }

    // ---- Komutlar ----
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("kasa") && args.length > 0 && args[0].equalsIgnoreCase("anahtar")) {
            keyCommand(sender, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            send(sender, "<gray>Konsol kullanimi: kasa anahtar \\<ver|al> \\<oyuncu|hepsi> \\<kasa> [adet]");
            return true;
        }
        if (!player.hasPermission("zencii.kasa.use")) {
            send(player, "<red>Yetkin yok.");
            return true;
        }
        switch (name) {
            case "kasa" -> menus.main(player);
            case "kasagui" -> admin.main(player);
            case "gunlukodul" -> claimDaily(player);
            default -> { }
        }
        return true;
    }

    private void keyCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("zencii.kasa.admin")) {
            send(sender, "<red>Yetkin yok.");
            return;
        }
        Crate crate = args.length >= 4 ? crates.get(args[3].toLowerCase(Locale.ROOT)) : null;
        int amount = 1;
        try {
            if (args.length >= 5) amount = Integer.parseInt(args[4]);
        } catch (NumberFormatException e) {
            amount = 0;
        }
        boolean give = args.length >= 2 && args[1].equalsIgnoreCase("ver");
        boolean take = args.length >= 2 && args[1].equalsIgnoreCase("al");
        if (crate == null || amount < 1 || amount > 1000 || !(give || take)) {
            send(sender, "<red>/kasa anahtar \\<ver|al> \\<oyuncu|hepsi> \\<kasa> [adet]");
            return;
        }
        List<OfflinePlayer> targets = new ArrayList<>();
        if (args[2].equalsIgnoreCase("hepsi")) {
            targets.addAll(getServer().getOnlinePlayers());
        } else {
            OfflinePlayer target = Bukkit.getPlayerExact(args[2]);
            if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[2]);
            if (target != null) targets.add(target);
        }
        if (targets.isEmpty()) {
            send(sender, "<red>Oyuncu bulunamadi.");
            return;
        }
        for (OfflinePlayer target : targets) giveKeys(target, crate, give ? amount : -amount);
        data.save();
        send(sender, "<green>Tamam: <oyuncu> oyuncu, <adet> anahtar.",
                value("oyuncu", targets.size()), value("adet", amount));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equals("kasa") || !sender.hasPermission("zencii.kasa.admin")) return List.of();
        List<String> options = switch (args.length) {
            case 1 -> List.of("anahtar");
            case 2 -> List.of("ver", "al");
            case 3 -> {
                List<String> names = new ArrayList<>(getServer().getOnlinePlayers().stream().map(Player::getName).toList());
                names.add("hepsi");
                yield names;
            }
            case 4 -> crates.all().stream().map(c -> c.id).toList();
            default -> List.of();
        };
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
