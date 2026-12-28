package app.zencii.kasa;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** crates.yml */
final class Crates {

    private final KasaPlugin plugin;
    private final File file;
    private final Map<String, Crate> crates = new LinkedHashMap<>();

    Crates(KasaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "crates.yml");
        if (file.exists()) load();
        else defaults();
    }

    List<Crate> all() {
        return new ArrayList<>(crates.values());
    }

    Crate get(String id) {
        return crates.get(id);
    }

    Crate create() {
        int n = 1;
        while (crates.containsKey("kasa" + n)) n++;
        Crate crate = new Crate("kasa" + n, "<white><bold>Yeni Kasa " + n);
        crates.put(crate.id, crate);
        save();
        return crate;
    }

    void delete(Crate crate) {
        crates.remove(crate.id);
        save();
    }

    private void load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception e) {
            throw new IllegalStateException("crates.yml okunamadi", e);
        }
        ConfigurationSection root = yaml.getConfigurationSection("kasalar");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            Crate c = new Crate(id, s.getString("isim", id));
            Material block = Material.matchMaterial(s.getString("blok", "SHULKER_BOX"));
            if (block != null && Tag.SHULKER_BOXES.isTagged(block)) c.block = block;
            c.enabled = s.getBoolean("aktif", true);
            c.hologram = s.getBoolean("hologram", true);
            c.animation = s.getBoolean("animasyon", true);
            c.permission = s.getString("izin", "");
            try {
                c.mode = Crate.Mode.valueOf(s.getString("dagitim", "KAPALI"));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Gecersiz dagitim turu: " + id);
            }
            c.hours = s.getDouble("saat", 2);
            c.multiplier = s.getDouble("carpan", 2);
            c.maxHours = s.getDouble("en-fazla-saat", 32);
            ConfigurationSection rewards = s.getConfigurationSection("oduller");
            if (rewards != null) {
                for (String key : rewards.getKeys(false)) {
                    ConfigurationSection r = rewards.getConfigurationSection(key);
                    if (r == null) continue;
                    Crate.Reward reward = new Crate.Reward();
                    reward.item = r.getItemStack("esya");
                    reward.money = r.getDouble("para");
                    reward.command = r.getString("komut");
                    reward.weight = Math.max(0.1, r.getDouble("sans", 10));
                    reward.announce = r.getBoolean("duyur");
                    if (reward.item != null || reward.money > 0 || reward.command != null) c.rewards.add(reward);
                }
            }
            crates.put(id, c);
        }
    }

    void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.createSection("kasalar");
        for (Crate c : crates.values()) {
            String path = "kasalar." + c.id + ".";
            yaml.set(path + "isim", c.name);
            yaml.set(path + "blok", c.block.name());
            yaml.set(path + "aktif", c.enabled);
            yaml.set(path + "hologram", c.hologram);
            yaml.set(path + "animasyon", c.animation);
            yaml.set(path + "izin", c.permission);
            yaml.set(path + "dagitim", c.mode.name());
            yaml.set(path + "saat", c.hours);
            yaml.set(path + "carpan", c.multiplier);
            yaml.set(path + "en-fazla-saat", c.maxHours);
            int i = 0;
            for (Crate.Reward r : c.rewards) {
                String p = path + "oduller.o" + (i++) + ".";
                if (r.item != null) yaml.set(p + "esya", r.item);
                if (r.money > 0) yaml.set(p + "para", r.money);
                if (r.command != null) yaml.set(p + "komut", r.command);
                yaml.set(p + "sans", r.weight);
                yaml.set(p + "duyur", r.announce);
            }
        }
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "crates.yml kaydedilemedi", e);
        }
    }

    // ---- Hazir kasalar ----
    private void defaults() {
        Crate daily = new Crate("gunluk", "<gradient:#00e676:#00b0ff><bold>Gunluk Kasa</bold></gradient>");
        daily.block = Material.LIME_SHULKER_BOX;
        daily.mode = Crate.Mode.GUNLUK;
        item(daily, Material.COOKED_BEEF, 16, 20);
        item(daily, Material.IRON_INGOT, 8, 16);
        item(daily, Material.GOLD_INGOT, 6, 10);
        item(daily, Material.EXPERIENCE_BOTTLE, 16, 10);
        item(daily, Material.ARROW, 32, 10);
        item(daily, Material.GOLDEN_APPLE, 3, 8);
        item(daily, Material.DIAMOND, 2, 8);
        money(daily, 250, 12);
        money(daily, 1000, 3);
        item(daily, Material.NAME_TAG, 1, 3);
        item(daily, Material.SADDLE, 1, 2);

        Crate loyal = new Crate("sadik", "<gradient:#ffb300:#ff5e00><bold>Sadik Oyuncu Kasasi</bold></gradient>");
        loyal.block = Material.ORANGE_SHULKER_BOX;
        loyal.mode = Crate.Mode.SADAKAT;
        item(loyal, Material.DIAMOND, 6, 16);
        item(loyal, Material.EXPERIENCE_BOTTLE, 32, 12);
        item(loyal, Material.GOLDEN_APPLE, 8, 10);
        item(loyal, Material.ENDER_PEARL, 16, 10);
        money(loyal, 2500, 12);
        money(loyal, 10000, 2).announce = true;
        enchanted(loyal, Material.DIAMOND_PICKAXE, 8, Enchantment.EFFICIENCY, 3, Enchantment.UNBREAKING, 2);
        enchanted(loyal, Material.DIAMOND_SWORD, 8, Enchantment.SHARPNESS, 3, Enchantment.LOOTING, 2);
        item(loyal, Material.NETHERITE_SCRAP, 1, 5);
        item(loyal, Material.SHULKER_SHELL, 2, 4);
        item(loyal, Material.TOTEM_OF_UNDYING, 1, 3).announce = true;

        Crate event = new Crate("etkinlik", "<gradient:#b388ff:#ff4081><bold>Etkinlik Kasasi</bold></gradient>");
        event.block = Material.PURPLE_SHULKER_BOX;
        item(event, Material.DIAMOND, 16, 16);
        item(event, Material.EXPERIENCE_BOTTLE, 64, 12);
        money(event, 7500, 12);
        item(event, Material.NETHERITE_INGOT, 1, 8);
        item(event, Material.TOTEM_OF_UNDYING, 1, 8);
        item(event, Material.SHULKER_SHELL, 4, 8);
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        book.editMeta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(Enchantment.MENDING, 1, true));
        add(event, book, 8);
        enchanted(event, Material.DIAMOND_CHESTPLATE, 6, Enchantment.PROTECTION, 4, Enchantment.UNBREAKING, 3);
        enchanted(event, Material.DIAMOND_PICKAXE, 6, Enchantment.EFFICIENCY, 5, Enchantment.FORTUNE, 3);
        item(event, Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 1, 5);
        item(event, Material.ENCHANTED_GOLDEN_APPLE, 1, 3).announce = true;
        item(event, Material.ELYTRA, 1, 1.5).announce = true;
        item(event, Material.BEACON, 1, 1).announce = true;

        for (Crate c : List.of(daily, loyal, event)) crates.put(c.id, c);
        save();
    }

    private static Crate.Reward add(Crate crate, ItemStack stack, double weight) {
        Crate.Reward reward = new Crate.Reward();
        reward.item = stack;
        reward.weight = weight;
        crate.rewards.add(reward);
        return reward;
    }

    private static Crate.Reward item(Crate crate, Material material, int amount, double weight) {
        return add(crate, new ItemStack(material, amount), weight);
    }

    private static void enchanted(Crate crate, Material material, double weight,
                                  Enchantment first, int firstLevel, Enchantment second, int secondLevel) {
        ItemStack stack = new ItemStack(material);
        stack.addEnchantment(first, firstLevel);
        stack.addEnchantment(second, secondLevel);
        add(crate, stack, weight);
    }

    private static Crate.Reward money(Crate crate, double amount, double weight) {
        Crate.Reward reward = new Crate.Reward();
        reward.money = amount;
        reward.weight = weight;
        crate.rewards.add(reward);
        return reward;
    }
}
