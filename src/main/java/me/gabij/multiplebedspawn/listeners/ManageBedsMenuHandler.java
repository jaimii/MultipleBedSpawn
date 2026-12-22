package me.gabij.multiplebedspawn.listeners;

import io.papermc.paper.event.player.AsyncChatEvent;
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
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

import static me.gabij.multiplebedspawn.utils.BedsUtils.removePlayerBed;
import static me.gabij.multiplebedspawn.utils.PlayerUtils.getPlayerBedsCount;

public class ManageBedsMenuHandler implements Listener {

    private static final Component GUI_TITLE = Component.text("Manage Your Beds", NamedTextColor.BLUE, TextDecoration.BOLD);
    private static final Component COORDS_LABEL = Component.text("Coords: ", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component BIOME_LABEL = Component.text("Biome: ", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component RENAME_HINT = Component.text("Left-Click to Rename", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component DELETE_HINT = Component.text("Right-Click to Delete", NamedTextColor.RED, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component CLOSE_NAME = Component.text("Close Menu", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);

    private static MultipleBedSpawn plugin;
    private static final Map<UUID, String> renamingPlayers = new HashMap<>();

    public ManageBedsMenuHandler(MultipleBedSpawn plugin) {
        ManageBedsMenuHandler.plugin = plugin;
    }

    public static void openManageMenu(Player p) {
        PlayerBedsData playerBedsData = BedDataCache.get(p);
        int playerBedsCount = getPlayerBedsCount(p, p.getWorld());

        if (playerBedsCount > 0) {
            int bedCount = playerBedsCount + 1;
            int invSize = Math.min(54, ((bedCount + 8) / 9) * 9);
            BedMenuHolder holder = new BedMenuHolder(BedMenuHolder.MenuType.MANAGE, false);
            Inventory gui = Bukkit.createInventory(holder, invSize, GUI_TITLE);
            holder.setInventory(gui);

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

                List<Component> lore = new ArrayList<>(6);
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

                lore.add(Component.empty());
                lore.add(RENAME_HINT);
                lore.add(DELETE_HINT);

                itemMeta.getPersistentDataContainer().set(Keys.UUID, PersistentDataType.STRING, uuid);
                itemMeta.lore(lore);
                item.setItemMeta(itemMeta);
                gui.setItem(slotIndex++, item);
            }

            ItemStack closeItem = new ItemStack(Material.BARRIER, 1);
            ItemMeta closeMeta = closeItem.getItemMeta();
            closeMeta.displayName(CLOSE_NAME);
            closeItem.setItemMeta(closeMeta);
            gui.setItem(invSize - 1, closeItem);

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (p.isOnline()) p.openInventory(gui);
            });
        } else {
            p.sendMessage(Component.text("You do not have any registered beds to manage.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof BedMenuHolder holder)
                || holder.getType() != BedMenuHolder.MenuType.MANAGE) {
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
            if (uuid == null) return;

            if (e.getClick() == ClickType.RIGHT) {
                removePlayerBed(uuid, p);
                p.sendMessage(Component.text("Bed removed successfully.", NamedTextColor.YELLOW));
                Bukkit.getScheduler().runTaskLater(plugin, () -> openManageMenu(p), 1L);
            } else if (e.getClick() == ClickType.LEFT) {
                renamingPlayers.put(p.getUniqueId(), uuid);
                p.closeInventory();
                p.sendMessage(Component.text("Please type the new name for this bed in chat (or type 'cancel' to abort):", NamedTextColor.YELLOW));
            }
        } else if (clicked.getType() == Material.BARRIER) {
            p.closeInventory();
        }
    }

    @EventHandler
    public void onPlayerChat(AsyncChatEvent event) {
        Player p = event.getPlayer();
        String bedUuid = renamingPlayers.remove(p.getUniqueId());
        if (bedUuid == null) return;

        event.setCancelled(true);
        String message = MultipleBedSpawn.LEGACY_SERIALIZER.serialize(event.message()).trim();

        if (message.equalsIgnoreCase("cancel")) {
            p.sendMessage(Component.text("Renaming cancelled.", NamedTextColor.RED));
            Bukkit.getScheduler().runTask(plugin, () -> openManageMenu(p));
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            PlayerBedsData playerBedsData = BedDataCache.get(p);
            if (playerBedsData != null && playerBedsData.hasBed(bedUuid)) {
                playerBedsData.getPlayerBedData().get(bedUuid).setBedName(message);
                BedDataCache.set(p, playerBedsData);

                Component displayName = BedsUtils.formatBedName(message, message);
                p.sendMessage(Component.text("Bed successfully renamed to: ", NamedTextColor.GREEN).append(displayName));
            }
            openManageMenu(p);
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        renamingPlayers.remove(event.getPlayer().getUniqueId());
    }
}