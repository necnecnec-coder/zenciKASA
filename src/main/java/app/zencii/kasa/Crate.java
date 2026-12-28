package app.zencii.kasa;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Bir kasa turu ve odulleri. */
final class Crate {

    /** Anahtarin nasil dagitildigi. */
    enum Mode {
        KAPALI("Sadece admin verir"),
        GUNLUK("Gunluk odul (/gunlukodul)"),
        SADAKAT("Sadakat (sure katlanir)"),
        SAATLIK("Her X saatte bir");

        final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    static final class Reward {
        ItemStack item;
        double money;
        String command;
        double weight = 10;
        boolean announce;
    }

    final String id;
    String name;
    Material block = Material.SHULKER_BOX;
    boolean enabled = true;
    boolean hologram = true;
    boolean animation = true;
    String permission = "";
    Mode mode = Mode.KAPALI;
    double hours = 2;
    double multiplier = 2;
    double maxHours = 32;
    final List<Reward> rewards = new ArrayList<>();

    Crate(String id, String name) {
        this.id = id;
        this.name = name;
    }

    double totalWeight() {
        return rewards.stream().mapToDouble(r -> r.weight).sum();
    }

    /** claimed: daha once kac sadakat anahtari alindi. */
    long intervalSeconds(int claimed) {
        double value = hours;
        if (mode == Mode.SADAKAT) value = Math.min(hours * Math.pow(multiplier, claimed), Math.max(hours, maxHours));
        return Math.max(60, Math.round(value * 3600));
    }
}
