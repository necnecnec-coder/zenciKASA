package app.zencii.kasa;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /kasa menusu ve icerik onizleme. */
final class PlayerMenus {

    private final KasaPlugin plugin;

    PlayerMenus(KasaPlugin plugin) {
        this.plugin = plugin;
    }

    static void lore(ItemStack stack, List<String> lines) {
        stack.editMeta(meta -> {
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            if (meta.lore() != null) lore.addAll(meta.lore());
            lines.forEach(line -> lore.add(Gui.text(line)));
            meta.lore(lore);
        });
    }

    static String duration(long seconds) {
        return seconds / 3600 + " saat " + seconds % 3600 / 60 + " dakika";
    }

    void main(Player player) {
        UUID id = player.getUniqueId();
        Gui gui = new Gui("<gradient:#b388ff:#ff4081><bold>Kasalar</bold></gradient>", 6, true);
        int i = 0;
        for (Crate crate : plugin.crates().all()) {
            if (i >= Gui.INNER.length) break;
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Anahtarin: <white>" + plugin.data().keys(id, crate.id));
            if (crate.mode == Crate.Mode.SADAKAT || crate.mode == Crate.Mode.SAATLIK) {
                long left = crate.intervalSeconds(plugin.data().claimed(id, crate.id)) - plugin.data().progress(id, crate.id);
                lore.add("<gray>Sonraki anahtar: <yellow>" + duration(Math.max(0, left)));
            } else if (crate.mode == Crate.Mode.GUNLUK) {
                lore.add(plugin.data().dailyReady(id) ? "<green>Gunluk anahtar hazir!" : "<red>Bugunku alindi");
            }
            lore.add(" ");
            if (!crate.enabled) lore.add("<red>Su an kapali");
            lore.add("<aqua>Sol tik: <gray>icindekiler");
            if (plugin.getConfig().getBoolean("menuden-ac", true)) lore.add("<green>Sag tik: <gray>ac");
            gui.set(Gui.INNER[i++], Gui.item(crate.block, crate.name, lore.toArray(String[]::new)), click -> {
                if (click.isRightClick() && plugin.getConfig().getBoolean("menuden-ac", true)) {
                    plugin.openings().open(player, crate);
                } else if (click.isLeftClick()) {
                    preview(player, crate);
                }
            });
        }
        gui.set(49, Gui.item(Material.CLOCK, "<yellow><bold>Gunluk Odul", "<dark_gray>/gunlukodul"), click -> {
            plugin.claimDaily(player);
            main(player);
        });
        gui.open(player);
    }

    void preview(Player player, Crate crate) {
        page(player, crate, 0);
    }

    private void page(Player player, Crate crate, int page) {
        int size = Gui.INNER.length;
        int pages = Math.max(1, (crate.rewards.size() + size - 1) / size);
        int current = Math.max(0, Math.min(page, pages - 1));
        Gui gui = new Gui(crate.name + " <dark_gray>(" + (current + 1) + "/" + pages + ")", 6, true);
        double total = crate.totalWeight();
        for (int i = 0; i < size && current * size + i < crate.rewards.size(); i++) {
            Crate.Reward reward = crate.rewards.get(current * size + i);
            ItemStack icon = plugin.openings().icon(reward);
            lore(icon, List.of(" ", "<gray>Cikma sansi: <yellow>%"
                    + String.format(Locale.US, "%.1f", reward.weight * 100 / total)));
            gui.set(Gui.INNER[i], icon, null);
        }
        if (current > 0) gui.set(48, Gui.item(Material.ARROW, "<yellow>Onceki"), c -> page(player, crate, current - 1));
        if (current < pages - 1) gui.set(50, Gui.item(Material.ARROW, "<yellow>Sonraki"), c -> page(player, crate, current + 1));
        gui.set(49, Gui.item(Material.OAK_DOOR, "<red>Kasalar",
                "<gray>Anahtarin: <white>" + plugin.data().keys(player.getUniqueId(), crate.id)), c -> main(player));
        gui.open(player);
    }
}
