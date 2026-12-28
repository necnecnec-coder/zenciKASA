package app.zencii.kasa;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.DoubleConsumer;

/** /kasagui: her sey buradan ayarlanir. */
final class AdminMenus {

    private final KasaPlugin plugin;

    AdminMenus(KasaPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean denied(Player player) {
        return !player.hasPermission("zencii.kasa.admin");
    }

    /** Kasa silinmis olabilir (baska bir yonetici). */
    private boolean gone(Player player, Crate crate) {
        if (denied(player)) return true;
        if (plugin.crates().get(crate.id) == crate) return false;
        main(player);
        return true;
    }

    private void saved() {
        plugin.crates().save();
    }

    void main(Player player) {
        if (denied(player)) return;
        Gui gui = new Gui("<red><bold>Kasa Yonetimi", 6, true);
        int i = 0;
        for (Crate crate : plugin.crates().all()) {
            if (i >= Gui.INNER.length) break;
            gui.set(Gui.INNER[i++], Gui.item(crate.block, crate.name, "<gray>Kod: <white>" + crate.id,
                    "<gray>Odul: <white>" + crate.rewards.size(), "<gray>" + crate.mode.label, " ",
                    "<yellow>Tikla ve duzenle"), c -> edit(player, crate));
        }
        gui.set(47, Gui.item(Material.LIME_DYE, "<green><bold>Yeni kasa"), c -> edit(player, plugin.crates().create()));
        boolean menu = plugin.getConfig().getBoolean("menuden-ac", true);
        gui.set(49, Gui.item(menu ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE, "<yellow><bold>Menuden kasa acma",
                menu ? "<green>Acik" : "<red>Kapali"), c -> {
            plugin.getConfig().set("menuden-ac", !menu);
            plugin.saveConfig();
            main(player);
        });
        int afk = plugin.getConfig().getInt("afk-dakika", 5);
        gui.set(51, Gui.item(Material.GRAY_BED, "<yellow><bold>AFK siniri (dk)", "<gray>Deger: <white>" + afk,
                "<gray>0 = AFK sure de sayilir", "<green>Sol: <gray>+1  <red>Sag: <gray>-1"), c -> {
            plugin.getConfig().set("afk-dakika", Math.max(0, Math.min(120, afk + (c.isRightClick() ? -1 : 1))));
            plugin.saveConfig();
            main(player);
        });
        gui.open(player);
    }

    private void toggle(Gui gui, int slot, String name, boolean on, Runnable action) {
        gui.set(slot, Gui.item(on ? Material.LIME_DYE : Material.GRAY_DYE, "<yellow><bold>" + name,
                on ? "<green>Acik" : "<red>Kapali"), c -> action.run());
    }

    private void edit(Player player, Crate crate) {
        if (gone(player, crate)) return;
        Gui gui = new Gui("<red><bold>Duzenle: <white>" + crate.id, 6, true);
        gui.set(4, Gui.item(crate.block, crate.name), null);
        gui.set(10, Gui.item(Material.CHEST, "<gold><bold>Oduller", "<gray>" + crate.rewards.size() + " odul"),
                c -> rewards(player, crate, 0));
        gui.set(11, Gui.item(Material.NAME_TAG, "<yellow><bold>Ismi degistir", "<gray>Renk kodu yazabilirsin"),
                c -> plugin.prompt(player, "Yeni kasa ismini yaz", text -> {
                    crate.name = text.length() > 80 ? text.substring(0, 80) : text;
                    saved();
                    edit(player, crate);
                }));
        gui.set(12, Gui.item(Material.PINK_DYE, "<light_purple><bold>Shulker rengi", "<gray>Sol: ileri, Sag: geri"), c -> {
            List<Material> colors = Tag.SHULKER_BOXES.getValues().stream()
                    .sorted(Comparator.comparing(Material::name)).toList();
            crate.block = colors.get(Math.floorMod(colors.indexOf(crate.block) + (c.isRightClick() ? -1 : 1), colors.size()));
            saved();
            recolor(crate);
            edit(player, crate);
        });
        gui.set(13, Gui.item(Material.HOPPER, "<aqua><bold>Anahtar dagitimi", "<white>" + crate.mode.label,
                "<gray>Tikla ve degistir"), c -> {
            crate.mode = Crate.Mode.values()[(crate.mode.ordinal() + 1) % Crate.Mode.values().length];
            saved();
            edit(player, crate);
        });
        if (crate.mode == Crate.Mode.SADAKAT || crate.mode == Crate.Mode.SAATLIK) {
            number(gui, player, crate, 14, "Kac saatte bir (ilk)", crate.hours, 0.5, 0.5, 240, v -> crate.hours = v);
        }
        if (crate.mode == Crate.Mode.SADAKAT) {
            number(gui, player, crate, 15, "Katlanma carpani", crate.multiplier, 0.5, 1, 4, v -> crate.multiplier = v);
            number(gui, player, crate, 16, "En fazla saat", crate.maxHours, 4, 1, 720, v -> crate.maxHours = v);
        }
        toggle(gui, 28, "Kasa acik", crate.enabled, () -> {
            crate.enabled = !crate.enabled;
            saved();
            edit(player, crate);
        });
        toggle(gui, 29, "Hologram", crate.hologram, () -> {
            crate.hologram = !crate.hologram;
            saved();
            edit(player, crate);
        });
        toggle(gui, 30, "Acilis animasyonu", crate.animation, () -> {
            crate.animation = !crate.animation;
            saved();
            edit(player, crate);
        });
        gui.set(31, Gui.item(Material.IRON_DOOR, "<yellow><bold>Acma izni (LuckPerms)",
                "<gray>Su an: <white>" + (crate.permission.isEmpty() ? "herkes" : crate.permission),
                "<gray>Tikla, izni yaz (herkes icin: yok)"),
                c -> plugin.prompt(player, "Izni yaz (ornek: group.vip), herkes icin: yok", text -> {
                    crate.permission = text.equalsIgnoreCase("yok") ? "" : text.replace(" ", "");
                    saved();
                    edit(player, crate);
                }));
        gui.set(33, Gui.item(crate.block, "<green><bold>Kasayi al", "<gray>Yere koyunca calisir"), c -> {
            player.getInventory().addItem(Blocks.item(plugin, crate));
            plugin.send(player, "<green>Kasa envanterine eklendi.");
        });
        gui.set(34, Gui.item(Material.TRIPWIRE_HOOK, "<gold><bold>Anahtar ver"), c -> give(player, crate, 0));
        gui.set(43, Gui.item(Material.LAVA_BUCKET, "<red><bold>Kasayi sil", "<gray>Shift + sag tik"), c -> {
            if (c != ClickType.SHIFT_RIGHT) return;
            for (var entry : new ArrayList<>(plugin.data().placed().entrySet())) {
                if (entry.getValue().equals(crate.id)) plugin.data().remove(entry.getKey());
            }
            plugin.crates().delete(crate);
            main(player);
        });
        gui.set(49, Gui.item(Material.OAK_DOOR, "<red>Geri"), c -> main(player));
        gui.open(player);
    }

    /** Yerdeki kasalarin rengini gunceller (yuklu alanlarda). */
    private void recolor(Crate crate) {
        for (var entry : plugin.data().placed().entrySet()) {
            if (!entry.getValue().equals(crate.id)) continue;
            String[] p = entry.getKey().split(";");
            var world = Bukkit.getWorld(p[0]);
            if (world == null) continue;
            Block block = world.getBlockAt(Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
            if (Tag.SHULKER_BOXES.isTagged(block.getType())) block.setType(crate.block);
        }
    }

    private void number(Gui gui, Player player, Crate crate, int slot, String name, double value,
                        double step, double min, double max, DoubleConsumer setter) {
        gui.set(slot, Gui.item(Material.CLOCK, "<yellow><bold>" + name, "<gray>Deger: <white>" + value,
                "<green>Sol: <gray>+" + step, "<red>Sag: <gray>-" + step, "<aqua>Shift: <gray>4 kat"), c -> {
            double change = step * (c.isShiftClick() ? 4 : 1) * (c.isRightClick() ? -1 : 1);
            setter.accept(Math.max(min, Math.min(max, value + change)));
            saved();
            edit(player, crate);
        });
    }

    private void rewards(Player player, Crate crate, int page) {
        if (gone(player, crate)) return;
        int size = Gui.INNER.length;
        int pages = Math.max(1, (crate.rewards.size() + size - 1) / size);
        int current = Math.max(0, Math.min(page, pages - 1));
        Gui gui = new Gui("<gold><bold>Oduller <dark_gray>(" + (current + 1) + "/" + pages + ")", 6, true);
        for (int i = 0; i < size && current * size + i < crate.rewards.size(); i++) {
            Crate.Reward reward = crate.rewards.get(current * size + i);
            ItemStack icon = plugin.openings().icon(reward);
            PlayerMenus.lore(icon, List.of(" ", "<gray>Agirlik: <white>" + reward.weight, "<yellow>Tikla ve duzenle"));
            gui.set(Gui.INNER[i], icon, c -> reward(player, crate, reward));
        }
        gui.set(4, Gui.item(Material.BOOK, "<yellow><bold>Esya eklemek icin", "<gray>envanterindeki esyaya tikla",
                "<gray>(buyu ve ismi korunur)"), null);
        gui.onOwnItem(stack -> {
            Crate.Reward reward = new Crate.Reward();
            reward.item = stack.clone();
            crate.rewards.add(reward);
            saved();
            rewards(player, crate, Integer.MAX_VALUE);
        });
        gui.set(46, Gui.item(Material.EMERALD, "<green><bold>Para odulu ekle"),
                c -> plugin.prompt(player, "Para miktarini yaz", text -> {
                    try {
                        double amount = Double.parseDouble(text);
                        if (Double.isFinite(amount) && amount > 0 && amount <= 1_000_000_000) {
                            Crate.Reward reward = new Crate.Reward();
                            reward.money = amount;
                            crate.rewards.add(reward);
                            saved();
                        }
                    } catch (NumberFormatException e) {
                        plugin.send(player, "<red>Gecersiz sayi.");
                    }
                    rewards(player, crate, Integer.MAX_VALUE);
                }));
        gui.set(52, Gui.item(Material.COMMAND_BLOCK, "<light_purple><bold>Komut odulu ekle",
                "<gray>Konsoldan calisir, {oyuncu} yazilabilir", "<gray>Ornek: lp user {oyuncu} parent addtemp vip 1d"),
                c -> plugin.prompt(player, "Komutu yaz (basinda / olmadan)", text -> {
                    Crate.Reward reward = new Crate.Reward();
                    reward.command = text.startsWith("/") ? text.substring(1) : text;
                    crate.rewards.add(reward);
                    saved();
                    rewards(player, crate, Integer.MAX_VALUE);
                }));
        if (current > 0) gui.set(48, Gui.item(Material.ARROW, "<yellow>Onceki"), c -> rewards(player, crate, current - 1));
        if (current < pages - 1) gui.set(50, Gui.item(Material.ARROW, "<yellow>Sonraki"), c -> rewards(player, crate, current + 1));
        gui.set(49, Gui.item(Material.OAK_DOOR, "<red>Geri"), c -> edit(player, crate));
        gui.open(player);
    }

    private void reward(Player player, Crate crate, Crate.Reward reward) {
        if (gone(player, crate) || !crate.rewards.contains(reward)) return;
        Gui gui = new Gui("<gold><bold>Odul Ayari", 5, true);
        ItemStack icon = plugin.openings().icon(reward);
        PlayerMenus.lore(icon, List.of(" ", "<gray>Agirlik: <white>" + reward.weight,
                "<gray>Sans: <yellow>%" + Math.round(reward.weight * 1000 / crate.totalWeight()) / 10.0));
        gui.set(13, icon, null);
        double[] steps = {-10, -1, -0.5, 0.5, 1, 10};
        int[] slots = {19, 20, 21, 23, 24, 25};
        for (int i = 0; i < steps.length; i++) {
            double step = steps[i];
            gui.set(slots[i], Gui.item(step < 0 ? Material.RED_STAINED_GLASS : Material.LIME_STAINED_GLASS,
                    (step < 0 ? "<red><bold>" : "<green><bold>+") + step, "<gray>Agirlik"), c -> {
                reward.weight = Math.max(0.5, Math.min(10_000, reward.weight + step));
                saved();
                reward(player, crate, reward);
            });
        }
        toggle(gui, 30, "Cikinca herkese duyur", reward.announce, () -> {
            reward.announce = !reward.announce;
            saved();
            reward(player, crate, reward);
        });
        gui.set(32, Gui.item(Material.LAVA_BUCKET, "<red><bold>Odulu sil", "<gray>Shift + sag tik"), c -> {
            if (c != ClickType.SHIFT_RIGHT) return;
            crate.rewards.remove(reward);
            saved();
            rewards(player, crate, 0);
        });
        gui.set(40, Gui.item(Material.OAK_DOOR, "<red>Geri"), c -> rewards(player, crate, 0));
        gui.open(player);
    }

    private void give(Player player, Crate crate, int page) {
        if (gone(player, crate)) return;
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        int size = Gui.INNER.length;
        int pages = Math.max(1, (online.size() + size - 1) / size);
        int current = Math.max(0, Math.min(page, pages - 1));
        Gui gui = new Gui("<gold><bold>Anahtar Ver: <white>" + crate.id, 6, true);
        String[] help = {"<green>Sol tik: <gray>1 anahtar", "<aqua>Sag tik: <gray>5 anahtar", "<light_purple>Shift: <gray>10 anahtar"};
        for (int i = 0; i < size && current * size + i < online.size(); i++) {
            Player target = online.get(current * size + i);
            UUID id = target.getUniqueId();
            ItemStack head = Gui.item(Material.PLAYER_HEAD, "<yellow><bold>" + target.getName(),
                    "<gray>Anahtari: <white>" + plugin.data().keys(id, crate.id), help[0], help[1], help[2]);
            head.editMeta(SkullMeta.class, m -> m.setOwningPlayer(target));
            gui.set(Gui.INNER[i], head, c -> {
                plugin.giveKeys(target, crate, amount(c));
                plugin.data().save();
                give(player, crate, current);
            });
        }
        gui.set(4, Gui.item(Material.BEACON, "<gold><bold>HERKESE ver", help[0], help[1], help[2]), c -> {
            for (Player target : Bukkit.getOnlinePlayers()) plugin.giveKeys(target, crate, amount(c));
            plugin.data().save();
            plugin.send(player, "<green>Herkese anahtar verildi.");
        });
        if (current > 0) gui.set(48, Gui.item(Material.ARROW, "<yellow>Onceki"), c -> give(player, crate, current - 1));
        if (current < pages - 1) gui.set(50, Gui.item(Material.ARROW, "<yellow>Sonraki"), c -> give(player, crate, current + 1));
        gui.set(49, Gui.item(Material.OAK_DOOR, "<red>Geri"), c -> edit(player, crate));
        gui.open(player);
    }

    private static int amount(ClickType click) {
        return click.isShiftClick() ? 10 : click.isRightClick() ? 5 : 1;
    }
}
