package app.zencii.kasa;

import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** Yerdeki kasalar: yerlestirme, tiklama ve koruma. */
final class Blocks implements Listener {

    private final KasaPlugin plugin;

    Blocks(KasaPlugin plugin) {
        this.plugin = plugin;
    }

    private static NamespacedKey tag(Plugin plugin) {
        return new NamespacedKey(plugin, "kasa");
    }

    /** Yoneticinin yere koyacagi kasa esyasi. */
    static ItemStack item(Plugin plugin, Crate crate) {
        ItemStack stack = Gui.item(crate.block, crate.name, "<gray>Yere koy: kasa olusur",
                "<gray>Kaldirmak icin egilip kir");
        stack.editMeta(meta -> meta.getPersistentDataContainer()
                .set(tag(plugin), PersistentDataType.STRING, crate.id));
        return stack;
    }

    private boolean isCrate(Block block) {
        // Blok baska bir yolla silindiyse kayit yok sayilir
        return plugin.data().crateAt(block) != null && Tag.SHULKER_BOXES.isTagged(block.getType());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        var meta = event.getItemInHand().getItemMeta();
        String id = meta == null ? null : meta.getPersistentDataContainer().get(tag(plugin), PersistentDataType.STRING);
        if (id == null) {
            // Silinmis bir kasanin kaydi uzerine baska blok konursa temizlenir
            plugin.data().remove(Data.key(event.getBlockPlaced()));
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("zencii.kasa.admin") || plugin.crates().get(id) == null) {
            event.setCancelled(true);
            return;
        }
        plugin.data().place(event.getBlockPlaced(), id);
        plugin.send(player, "<green>Kasa yerlestirildi.");
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || !isCrate(block)) return;
        Player player = event.getPlayer();
        boolean left = event.getAction() == Action.LEFT_CLICK_BLOCK;
        // Egilen yonetici sol tikla kasayi kirabilir
        if (left && player.isSneaking() && player.hasPermission("zencii.kasa.admin")) return;
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) return;
        Crate crate = plugin.crates().get(plugin.data().crateAt(block));
        if (crate == null || !player.hasPermission("zencii.kasa.use")) return;
        if (left) plugin.menus().preview(player, crate);
        else plugin.openings().open(player, crate);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isCrate(block)) return;
        Player player = event.getPlayer();
        if (!player.isSneaking() || !player.hasPermission("zencii.kasa.admin")) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        plugin.data().remove(Data.key(block));
        plugin.send(player, "<yellow>Kasa kaldirildi.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isCrate);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isCrate);
    }

    private boolean any(List<Block> blocks) {
        return blocks.stream().anyMatch(this::isCrate);
    }

    @EventHandler
    public void onExtend(BlockPistonExtendEvent event) {
        if (any(event.getBlocks())) event.setCancelled(true);
    }

    @EventHandler
    public void onRetract(BlockPistonRetractEvent event) {
        if (any(event.getBlocks())) event.setCancelled(true);
    }

    @EventHandler
    public void onEntityChange(EntityChangeBlockEvent event) {
        if (isCrate(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler
    public void onDispense(BlockDispenseEvent event) {
        var meta = event.getItem().getItemMeta();
        if (meta != null && meta.getPersistentDataContainer().has(tag(plugin))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopper(InventoryMoveItemEvent event) {
        var location = event.getDestination().getLocation();
        if (location != null && isCrate(location.getBlock())) event.setCancelled(true);
    }
}
