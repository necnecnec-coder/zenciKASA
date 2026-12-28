package app.zencii.kasa;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** Kasalarin ustundeki yazi, donen anahtar ve parcacik efekti. Diske kaydedilmez. */
final class Holograms {

    private static final String TAG = "zencikasa_holo";

    private record Holo(TextDisplay text, ItemDisplay icon) {
        boolean valid() {
            return text.isValid() && icon.isValid();
        }

        void remove() {
            text.remove();
            icon.remove();
        }
    }

    private final KasaPlugin plugin;
    private final Map<String, Holo> holos = new HashMap<>();
    private int tick;

    Holograms(KasaPlugin plugin) {
        this.plugin = plugin;
    }

    void clear() {
        holos.values().forEach(Holo::remove);
        holos.clear();
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntitiesByClass(Display.class)) {
                if (entity.getScoreboardTags().contains(TAG)) entity.remove();
            }
        }
    }

    /** 10 tickte bir calisir. */
    void update() {
        tick++;
        holos.keySet().removeIf(key -> {
            if (plugin.data().placed().containsKey(key)) return false;
            holos.get(key).remove();
            return true;
        });
        for (var entry : plugin.data().placed().entrySet()) {
            String[] p = entry.getKey().split(";");
            World world = Bukkit.getWorld(p[0]);
            Crate crate = plugin.crates().get(entry.getValue());
            if (world == null || crate == null) continue;
            int x = Integer.parseInt(p[1]);
            int y = Integer.parseInt(p[2]);
            int z = Integer.parseInt(p[3]);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) continue;
            Location center = new Location(world, x + 0.5, y + 0.5, z + 0.5);
            Holo holo = holos.get(entry.getKey());
            if (holo != null && (!holo.valid() || !crate.hologram)) {
                holo.remove();
                holos.remove(entry.getKey());
                holo = null;
            }
            if (!crate.hologram) continue;
            if (holo == null) {
                holo = spawn(center);
                holos.put(entry.getKey(), holo);
            }
            holo.text().text(Gui.text(crate.name
                    + "<newline><gray>" + crate.mode.label
                    + "<newline><green><bold>Sag tik</bold></green> <white>» Kasayi ac"
                    + "<newline><aqua><bold>Sol tik</bold></aqua> <white>» Icindekiler"
                    + (crate.enabled ? "" : "<newline><red><bold>KAPALI")));
            if (tick % 4 == 0) rotate(holo.icon(), tick / 4);
            if (crate.enabled && !center.getNearbyPlayers(24).isEmpty()) {
                for (int i = 0; i < 3; i++) {
                    double angle = tick * 0.4 + i * Math.PI * 2 / 3;
                    world.spawnParticle(Particle.END_ROD,
                            center.clone().add(Math.cos(angle) * 0.9, 0.1, Math.sin(angle) * 0.9), 1, 0, 0, 0, 0);
                }
            }
        }
    }

    private Holo spawn(Location center) {
        World world = center.getWorld();
        TextDisplay text = world.spawn(center.clone().add(0, 1.55, 0), TextDisplay.class, d -> {
            d.setBillboard(Display.Billboard.CENTER);
            d.setBackgroundColor(Color.fromARGB(110, 0, 0, 0));
            d.setShadowed(true);
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
        });
        ItemDisplay icon = world.spawn(center.clone().add(0, 1.15, 0), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.TRIAL_KEY));
            d.setPersistent(false);
            d.addScoreboardTag(TAG);
            d.setTransformation(transformation(0));
        });
        return new Holo(text, icon);
    }

    private static Transformation transformation(float angle) {
        return new Transformation(new Vector3f(), new AxisAngle4f(angle, 0, 1, 0),
                new Vector3f(0.6f, 0.6f, 0.6f), new AxisAngle4f());
    }

    private static void rotate(ItemDisplay icon, int step) {
        icon.setInterpolationDelay(0);
        icon.setInterpolationDuration(40);
        icon.setTransformation(transformation((float) ((step % 4) * Math.PI / 2)));
    }
}
