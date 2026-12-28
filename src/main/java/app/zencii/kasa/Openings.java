package app.zencii.kasa;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Kasa acma: anahtar duser, odul secilir, animasyon biter bitmez verilir. */
final class Openings {

    private record Pending(Crate crate, Crate.Reward reward) {}

    private final KasaPlugin plugin;
    private final Map<UUID, Pending> pending = new HashMap<>();

    Openings(KasaPlugin plugin) {
        this.plugin = plugin;
    }

    void open(Player player, Crate crate) {
        UUID id = player.getUniqueId();
        if (pending.containsKey(id)) return;
        if (!crate.enabled) {
            plugin.send(player, "<red>Bu kasa su an kapali.");
            return;
        }
        if (!crate.permission.isEmpty() && !player.hasPermission(crate.permission)) {
            plugin.send(player, "<red>Bu kasayi acma yetkin yok.");
            return;
        }
        List<Crate.Reward> pool = new ArrayList<>(crate.rewards);
        if (plugin.economy() == null) pool.removeIf(r -> r.money > 0);
        if (pool.isEmpty()) {
            plugin.send(player, "<red>Bu kasa bos.");
            return;
        }
        if (!plugin.data().takeKey(id, crate.id)) {
            plugin.message(player, "anahtar-yok");
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1f);
            return;
        }
        plugin.data().save();
        Crate.Reward won = pick(pool);
        pending.put(id, new Pending(crate, won));
        if (crate.animation) animate(player, crate, pool, won);
        else finish(player);
    }

    private static Crate.Reward pick(List<Crate.Reward> pool) {
        double total = pool.stream().mapToDouble(r -> r.weight).sum();
        double roll = ThreadLocalRandom.current().nextDouble(total);
        for (Crate.Reward reward : pool) {
            roll -= reward.weight;
            if (roll < 0) return reward;
        }
        return pool.get(pool.size() - 1);
    }

    private void animate(Player player, Crate crate, List<Crate.Reward> pool, Crate.Reward won) {
        Gui gui = new Gui(crate.name, 3, false) {
            @Override
            void onClose(Player closer) {
                finish(closer);
            }
        };
        for (int i = 0; i < 27; i++) gui.set(i, Gui.item(Material.BLACK_STAINED_GLASS_PANE, " "), null);
        gui.set(4, Gui.item(Material.HOPPER, "<yellow><bold>Kazanacagin odul"), null);

        int steps = 30;
        List<Crate.Reward> strip = new ArrayList<>();
        for (int i = 0; i < steps + 9; i++) strip.add(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
        strip.set(steps - 1 + 4, won);
        gui.open(player);

        new BukkitRunnable() {
            int step;
            int wait;

            @Override
            public void run() {
                if (!pending.containsKey(player.getUniqueId())
                        || player.getOpenInventory().getTopInventory().getHolder() != gui) {
                    finish(player);
                    cancel();
                    return;
                }
                if (wait-- > 0) return;
                if (step >= steps) {
                    finish(player);
                    cancel();
                    return;
                }
                for (int i = 0; i < 9; i++) gui.set(9 + i, icon(strip.get(step + i)), null);
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.4f);
                step++;
                wait = step < 16 ? 1 : step < 24 ? 3 : step < 28 ? 5 : 8;
                if (step == steps) wait = 25;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** Odulun menude gorunen hali. */
    ItemStack icon(Crate.Reward reward) {
        if (reward.item != null) return reward.item.clone();
        if (reward.money > 0) {
            return Gui.item(Material.EMERALD, "<green><bold>" + money(reward.money), "<gray>Para odulu");
        }
        return Gui.item(Material.COMMAND_BLOCK, "<light_purple><bold>Ozel odul",
                "<dark_gray>" + Gui.MM.escapeTags(reward.command));
    }

    String money(double amount) {
        var economy = plugin.economy();
        return economy == null ? String.valueOf((long) amount) : economy.format(amount);
    }

    private Component label(Crate.Reward reward) {
        if (reward.item != null) {
            Component name = reward.item.getItemMeta().hasDisplayName()
                    ? reward.item.getItemMeta().displayName()
                    : Component.translatable(reward.item.translationKey());
            return Component.text(reward.item.getAmount() + "x ").append(name);
        }
        return reward.money > 0 ? Component.text(money(reward.money)) : Component.text("Ozel odul");
    }

    /** Bekleyen odulu verir; birden fazla cagrilsa da bir kez verir. */
    void finish(Player player) {
        Pending p = pending.remove(player.getUniqueId());
        if (p == null) return;
        Crate.Reward reward = p.reward();
        if (reward.item != null) give(player, reward.item.clone());
        if (reward.money > 0) {
            var economy = plugin.economy();
            if (economy != null) economy.depositPlayer(player, reward.money);
        }
        if (reward.command != null) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), reward.command.replace("{oyuncu}", player.getName()));
        }
        Component label = label(reward);
        plugin.send(player, "<green>Kazandin: <white><odul>", Placeholder.component("odul", label));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        if (reward.announce) {
            Component message = Gui.MM.deserialize(plugin.getConfig().getString("mesajlar.duyuru", ""),
                    KasaPlugin.value("oyuncu", player.getName()), KasaPlugin.crateName(p.crate()),
                    Placeholder.component("odul", label));
            Bukkit.getOnlinePlayers().forEach(o -> o.sendMessage(message));
        }
    }

    private static void give(Player player, ItemStack stack) {
        var rest = player.isDead() ? List.of(stack) : player.getInventory().addItem(stack).values();
        for (ItemStack left : rest) {
            Item dropped = player.getWorld().dropItem(player.getLocation(), left);
            dropped.setOwner(player.getUniqueId());
        }
    }

    void finishAll() {
        for (Player player : Bukkit.getOnlinePlayers()) finish(player);
    }
}
