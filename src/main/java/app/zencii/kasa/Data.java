package app.zencii.kasa;

import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/** data.yml: anahtarlar, sureler, gunluk odul ve yerlestirilmis kasalar. */
final class Data {

    private final KasaPlugin plugin;
    private final File file;
    private final YamlConfiguration yaml = new YamlConfiguration();
    private final Map<String, String> placed = new LinkedHashMap<>();
    private boolean dirty;

    Data(KasaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        if (!file.exists()) return;
        try {
            yaml.load(file);
        } catch (Exception e) {
            // Anahtarlar silinmesin diye bozuk dosyada plugin acilmaz
            throw new IllegalStateException("data.yml okunamadi", e);
        }
        ConfigurationSection section = yaml.getConfigurationSection("kasalar");
        if (section != null) {
            for (String key : section.getKeys(false)) placed.put(key, section.getString(key));
        }
    }

    // ---- Anahtarlar ----
    int keys(UUID id, String crate) {
        return yaml.getInt("anahtar." + id + "." + crate);
    }

    void addKeys(UUID id, String crate, int amount) {
        set("anahtar." + id + "." + crate, (int) Math.max(0, Math.min(1_000_000L, (long) keys(id, crate) + amount)));
    }

    boolean takeKey(UUID id, String crate) {
        if (keys(id, crate) < 1) return false;
        addKeys(id, crate, -1);
        return true;
    }

    // ---- Gunluk odul ----
    boolean dailyReady(UUID id) {
        return !LocalDate.now().toString().equals(yaml.getString("gunluk." + id));
    }

    void claimDaily(UUID id) {
        set("gunluk." + id, LocalDate.now().toString());
    }

    boolean known(UUID id) {
        return yaml.getBoolean("oyuncu." + id);
    }

    void remember(UUID id) {
        set("oyuncu." + id, true);
    }

    // ---- Sure ----
    long progress(UUID id, String crate) {
        return yaml.getLong("sure." + id + "." + crate + ".saniye");
    }

    int claimed(UUID id, String crate) {
        return yaml.getInt("sure." + id + "." + crate + ".alinan");
    }

    void progress(UUID id, String crate, long seconds) {
        set("sure." + id + "." + crate + ".saniye", seconds);
    }

    void claimed(UUID id, String crate, int count) {
        set("sure." + id + "." + crate + ".alinan", count);
    }

    // ---- Yerlestirilmis kasalar ----
    static String key(Block block) {
        return block.getWorld().getName() + ";" + block.getX() + ";" + block.getY() + ";" + block.getZ();
    }

    Map<String, String> placed() {
        return placed;
    }

    String crateAt(Block block) {
        return placed.get(key(block));
    }

    void place(Block block, String crate) {
        placed.put(key(block), crate);
        dirty = true;
        save();
    }

    void remove(String key) {
        if (placed.remove(key) == null) return;
        dirty = true;
        save();
    }

    private void set(String path, Object value) {
        yaml.set(path, value);
        dirty = true;
    }

    void save() {
        if (!dirty) return;
        yaml.set("kasalar", null);
        placed.forEach((key, crate) -> yaml.set("kasalar." + key, crate));
        try {
            Files.createDirectories(file.getParentFile().toPath());
            File temp = new File(file.getParentFile(), "data.yml.tmp");
            yaml.save(temp);
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "data.yml kaydedilemedi", e);
        }
    }
}
