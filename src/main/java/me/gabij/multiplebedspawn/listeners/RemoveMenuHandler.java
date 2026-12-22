package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.BedData;
import me.gabij.multiplebedspawn.models.BedMenuHolder;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.BedsUtils;
import me.gabij.multiplebedspawn.utils.Keys;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static me.gabij.multiplebedspawn.utils.BedsUtils.removePlayerBed;
import static me.gabij.multiplebedspawn.utils.PlayerUtils.getPlayerBedsCount;

public class RemoveMenuHandler implements Listener {

    private static final Component COORDS_LABEL = Component.text("Coords: ", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component BIOME_LABEL = Component.text("Biome: ", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);

    private static MultipleBedSpawn plugin;
    private static Component cachedGuiTitle;
    private static Component cachedCloseName;

    public RemoveMenuHandler(MultipleBedSpawn plugin) {
        RemoveMenuHandler.plugin = plugin;
        String plainTitle = PlainTextComponentSerializer.plainText().serialize(
                MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(plugin.getMessages("remove-menu-title")));
        cachedGuiTitle = Component.text(plainTitle, NamedTextColor.BLUE, TextDecoration.BOLD);
        cachedCloseName = Component.text(plugin.getMessages("close-menu"), NamedTextColor.BLUE, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
    }

    public static void openRemoveMenu(Player p) {
        PlayerBedsData playerBedsData = BedDataCache.get(p);
        int playerBedsCount = getPlayerBedsCount(p, p.getWorld());

        if (playerBedsCount > 0) {
            int bedCount = playerBedsCount + 1;
            int invSize = Math.min(54, ((bedCount + 8) / 9) * 9);
            BedMenuHolder holder = new BedMenuHolder(BedMenuHolder.MenuType.REMOVE, false);
            Inventory gui = Bukkit.createInventory(holder, invSize, cachedGuiTitle);
            holder.setInventory(gui);

            populateRemoveItems(gui, p, playerBedsData, invSize);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) p.openInventory(gui);
            });
        }
    }

    public static void updateItens(Inventory gui, Player p) {
        if (!gui.getViewers().isEmpty()) {
            PlayerBedsData playerBedsData = BedDataCache.get(p);
            int playerBedsCount = getPlayerBedsCount(p, p.getWorld());

            if (playerBedsCount > 0) {
                gui.clear();
                populateRemoveItems(gui, p, playerBedsData, gui.getSize());
            } else {
                Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            }
        } else {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        }
    }

    private static void populateRemoveItems(Inventory gui, Player p, PlayerBedsData playerBedsData, int invSize) {
        HashMap<String, BedData> beds = playerBedsData.getPlayerBedData();
        boolean linkWorlds = plugin.getConfig().getBoolean("link-worlds");
        String currentWorldName = p.getWorld().getName();
        boolean disableWorld = plugin.getConfig().getBoolean("disable-bed-world-desc");
        boolean disableCoords = plugin.getConfig().getBoolean("disable-bed-coords-desc");
        String defaultNameTemplate = plugin.getMessages("default-bed-name");

        int slotIndex = 0;
        int displayIndex = 1;
        for (Map.Entry<String, BedData> entry : beds.entrySet()) {
            if (slotIndex >= invSize - 1) break;
            String uuid = entry.getKey();
            BedData bed = entry.getValue();
            if (bed == null || (!linkWorlds && !bed.getBedWorld().equalsIgnoreCase(currentWorldName))) {
                continue;
            }

            ItemStack item = new ItemStack(bed.getBedMaterial(), 1);
            ItemMeta itemMeta = item.getItemMeta();
            String bedName = defaultNameTemplate.replace("{1}", Integer.toString(displayIndex++));
            itemMeta.displayName(BedsUtils.formatBedName(bed.getBedName(), bedName));

            int bx = bed.getBlockX();
            int by = bed.getBlockY();
            int bz = bed.getBlockZ();

            List<Component> lore = new ArrayList<>(3);
            if (!disableWorld) {
                lore.add(Component.text(bed.getBedWorld().toUpperCase(), NamedTextColor.BLUE, TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false));
            }
            if (!disableCoords) {
                lore.add(COORDS_LABEL.append(
                        Component.text("X: " + bx + " Y: " + by + " Z: " + bz, NamedTextColor.AQUA)
                                .decoration(TextDecoration.BOLD, false)));
            }

            World world = Bukkit.getWorld(bed.getBedWorld());
            if (world != null) {
                org.bukkit.block.Biome biome = world.getBiome(bx, by, bz);
                lore.add(BIOME_LABEL.append(
                        Component.text(BedsUtils.formatBiomeName(biome.getKey().getKey()), NamedTextColor.AQUA)
                                .decoration(TextDecoration.BOLD, false)));
            }

            itemMeta.getPersistentDataContainer().set(Keys.UUID, PersistentDataType.STRING, uuid);
            itemMeta.lore(lore);
            item.setItemMeta(itemMeta);
            gui.setItem(slotIndex++, item);
        }

        ItemStack closeItem = new ItemStack(Material.BARRIER, 1);
        ItemMeta closeMeta = closeItem.getItemMeta();
        closeMeta.displayName(cachedCloseName);
        closeItem.setItemMeta(closeMeta);
        gui.setItem(invSize - 1, closeItem);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof BedMenuHolder holder)
                || holder.getType() != BedMenuHolder.MenuType.REMOVE) {
            return;
        }

        e.setCancelled(true);
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(e.getView().getTopInventory())) {
            return;
        }

        Player p = (Player) e.getWhoClicked();
        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) {
            return;
        }

        if (Tag.BEDS.isTagged(clicked.getType())) {
            String uuid = clicked.getItemMeta().getPersistentDataContainer().get(Keys.UUID, PersistentDataType.STRING);
            if (uuid != null) {
                removePlayerBed(uuid, p);
                updateItens(e.getClickedInventory(), p);
            }
        } else if (clicked.getType() == Material.BARRIER) {
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        }
    }
}