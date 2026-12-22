package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.BedData;
import me.gabij.multiplebedspawn.models.BedMenuHolder;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.BedsUtils;
import me.gabij.multiplebedspawn.utils.Keys;
import me.gabij.multiplebedspawn.utils.PlayerUtils;
import me.gabij.multiplebedspawn.utils.RunCommandUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class RespawnMenuHandler implements Listener {

    private static final Component COORDS_LABEL = Component.text("Coords: ", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component BIOME_LABEL = Component.text("Biome: ", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);
    private static final Component SPAWN_BUTTON_NAME = Component.text("SPAWN", NamedTextColor.BLUE, TextDecoration.BOLD)
            .decoration(TextDecoration.ITALIC, false);

    private static MultipleBedSpawn plugin;
    private static Component cachedGuiTitle;

    public RespawnMenuHandler(MultipleBedSpawn plugin) {
        RespawnMenuHandler.plugin = plugin;
        String plainTitle = PlainTextComponentSerializer.plainText().serialize(
                MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(plugin.getMessages("menu-title")));
        cachedGuiTitle = Component.text(plainTitle, NamedTextColor.BLUE, TextDecoration.BOLD);
    }

    public static void updateItens(Inventory gui, Player p, List<Integer> cooldownSlots) {
        if (gui.getViewers().isEmpty() || cooldownSlots.isEmpty()) {
            return;
        }

        boolean disableWorld = plugin.getConfig().getBoolean("disable-bed-world-desc");
        boolean disableCoords = plugin.getConfig().getBoolean("disable-bed-coords-desc");
        String cdTextTemplate = plugin.getMessages("cooldown-text");
        int optionsCount = 3 - (disableWorld ? 1 : 0) - (disableCoords ? 1 : 0);
        long now = System.currentTimeMillis();

        Iterator<Integer> it = cooldownSlots.iterator();
        while (it.hasNext()) {
            int slot = it.next();
            ItemStack item = gui.getItem(slot);
            if (item == null || !item.hasItemMeta()) {
                it.remove();
                continue;
            }

            ItemMeta itemMeta = item.getItemMeta();
            PersistentDataContainer data = itemMeta.getPersistentDataContainer();
            Long cooldown = data.get(Keys.COOLDOWN, PersistentDataType.LONG);

            if (cooldown == null) {
                it.remove();
                continue;
            }

            List<Component> lore = itemMeta.lore();
            if (cooldown > now) {
                String seconds = Long.toString((cooldown - now) / 1000);
                if (lore == null) {
                    lore = new ArrayList<>();
                }
                Component cdComp = MultipleBedSpawn.LEGACY_SERIALIZER
                        .deserialize("&6&l" + cdTextTemplate.replace("{1}", seconds))
                        .decoration(TextDecoration.ITALIC, false);
                if (lore.size() > optionsCount) {
                    lore.set(optionsCount, cdComp);
                } else {
                    lore.add(cdComp);
                }
            } else {
                if (lore != null && lore.size() > optionsCount) {
                    lore.remove(optionsCount);
                }
                data.remove(Keys.COOLDOWN);
                it.remove();
            }

            itemMeta.lore(lore);
            item.setItemMeta(itemMeta);
        }

        if (!cooldownSlots.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> updateItens(gui, p, cooldownSlots), 10L);
        }
    }

    public static void openRespawnMenu(Player p) {
        boolean isDeathRespawn = p.getPersistentDataContainer().has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);
        openRespawnMenu(p, isDeathRespawn);
    }

    public static void openRespawnMenu(Player p, boolean isDeathRespawn) {
        PlayerBedsData playerBedsData = BedDataCache.get(p);
        World targetWorld = isDeathRespawn ? PlayerUtils.getPlayerRespawnLoc(p).getWorld() : p.getWorld();
        int playerBedsCount = PlayerUtils.getPlayerBedsCount(p, targetWorld);

        if (isDeathRespawn && playerBedsCount <= 0) {
            Location fallback = PlayerUtils.getPlayerRespawnLoc(p);
            PlayerUtils.undoPropPlayer(p);
            if (fallback == null || !PlayerUtils.isInsideWorldBorder(fallback)) {
                fallback = PlayerUtils.getSafeZeroSpawn(p.getWorld());
            }
            p.teleport(fallback);
            return;
        }

        PlayerUtils.setPropPlayer(p, isDeathRespawn);

        int bedCount = playerBedsCount + 1;
        int invSize = Math.min(54, ((bedCount + 8) / 9) * 9);
        BedMenuHolder holder = new BedMenuHolder(BedMenuHolder.MenuType.RESPAWN, isDeathRespawn);
        Inventory gui = Bukkit.createInventory(holder, invSize, cachedGuiTitle);
        holder.setInventory(gui);

        HashMap<String, BedData> beds = playerBedsData.getPlayerBedData();
        boolean linkWorlds = plugin.getConfig().getBoolean("link-worlds");
        String currentWorldName = targetWorld != null ? targetWorld.getName() : p.getWorld().getName();
        boolean disableWorld = plugin.getConfig().getBoolean("disable-bed-world-desc");
        boolean disableCoords = plugin.getConfig().getBoolean("disable-bed-coords-desc");
        String defaultNameTemplate = plugin.getMessages("default-bed-name");
        long now = System.currentTimeMillis();

        List<Integer> cooldownSlots = new ArrayList<>();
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
            String defaultName = defaultNameTemplate.replace("{1}", Integer.toString(displayIndex++));
            itemMeta.displayName(BedsUtils.formatBedName(bed.getBedName(), defaultName));

            PersistentDataContainer data = itemMeta.getPersistentDataContainer();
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

            if (bed.getBedCooldown() > 0L) {
                long cooldown = bed.getBedCooldown();
                if (cooldown > now) {
                    data.set(Keys.COOLDOWN, PersistentDataType.LONG, cooldown);
                    cooldownSlots.add(slotIndex);
                } else {
                    bed.setBedCooldown(0L);
                }
            }

            data.set(Keys.UUID, PersistentDataType.STRING, uuid);
            itemMeta.lore(lore);
            item.setItemMeta(itemMeta);
            gui.setItem(slotIndex++, item);
        }

        if (!cooldownSlots.isEmpty()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> updateItens(gui, p, cooldownSlots), 10L);
        }

        ItemStack spawnItem = new ItemStack(Material.GRASS_BLOCK, 1);
        ItemMeta spawnMeta = spawnItem.getItemMeta();
        spawnMeta.displayName(SPAWN_BUTTON_NAME);
        spawnItem.setItemMeta(spawnMeta);
        gui.setItem(invSize - 1, spawnItem);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && p.getPersistentDataContainer().has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)) {
                p.openInventory(gui);
            }
        });
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof BedMenuHolder holder)
                || holder.getType() != BedMenuHolder.MenuType.RESPAWN) {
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

        PersistentDataContainer playerData = p.getPersistentDataContainer();
        boolean isDeathRespawn = holder.isDeathRespawn() || playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);
        PlayerBedsData playerBedsData = BedDataCache.get(p);
        int invSize = e.getView().getTopInventory().getSize();
        int index = e.getSlot();

        if (Tag.BEDS.isTagged(clicked.getType())) {
            ItemMeta itemMeta = clicked.getItemMeta();
            PersistentDataContainer data = itemMeta.getPersistentDataContainer();

            if (PlayerUtils.isBedOnCooldown(data)) {
                return;
            }

            String uuid = data.get(Keys.UUID, PersistentDataType.STRING);
            BedData targetBed = uuid != null ? playerBedsData.getPlayerBedData().get(uuid) : null;
            if (targetBed == null) {
                if (isDeathRespawn) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> openRespawnMenu(p, true), 1L);
                } else {
                    PlayerUtils.undoPropPlayer(p);
                }
                return;
            }

            World bedWorld = Bukkit.getWorld(targetBed.getBedWorld());
            int bx = targetBed.getBlockX();
            int by = targetBed.getBlockY();
            int bz = targetBed.getBlockZ();

            if (!PlayerUtils.isInsideWorldBorder(bedWorld, bx, bz)) {
                p.sendMessage(Component.text("That bed is outside the world border!", NamedTextColor.RED));
                return;
            }

            if (BedsUtils.checksIfBedExists(bedWorld, bx, by, bz, p, uuid, true)) {
                if (isDeathRespawn) {
                    PlayerUtils.teleportPlayer(p, data, playerData, playerBedsData, uuid, false);
                } else {
                    int windup = plugin.getConfig().getInt("magic-mirror.windup", 3);
                    PlayerUtils.undoPropPlayer(p);

                    if (windup > 0) {
                        MagicMirrorListener.startWarp(p, () -> {
                            boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
                            Location departLoc = p.getLocation();
                            if (enableLightning && departLoc.getWorld() != null) {
                                departLoc.getWorld().strikeLightningEffect(departLoc);
                            }
                            PlayerUtils.teleportPlayer(p, data, p.getPersistentDataContainer(), playerBedsData, uuid, true);
                        });
                    } else {
                        boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
                        Location departLoc = p.getLocation();
                        if (enableLightning && departLoc.getWorld() != null) {
                            departLoc.getWorld().strikeLightningEffect(departLoc);
                        }
                        PlayerUtils.teleportPlayer(p, data, playerData, playerBedsData, uuid, true);
                    }
                }
            } else {
                if (isDeathRespawn) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> openRespawnMenu(p, true), 1L);
                } else {
                    PlayerUtils.undoPropPlayer(p);
                }
            }
        } else if (index == invSize - 1 && clicked.getType() == Material.GRASS_BLOCK) {
            Location target = PlayerUtils.getSafeZeroSpawn(p.getWorld());

            if (isDeathRespawn) {
                PlayerUtils.undoPropPlayer(p);
                p.teleport(target);
                RunCommandUtils.runCommandOnSpawn(p);
            } else {
                PlayerUtils.undoPropPlayer(p);
                int windup = plugin.getConfig().getInt("magic-mirror.windup", 3);

                if (windup > 0) {
                    MagicMirrorListener.startWarp(p, () -> {
                        boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
                        Location departLoc = p.getLocation();
                        if (enableLightning && departLoc.getWorld() != null) {
                            departLoc.getWorld().strikeLightningEffect(departLoc);
                        }
                        p.teleport(target);
                        PlayerUtils.playTeleportEffects(target);
                        RunCommandUtils.runCommandOnSpawn(p);
                    });
                } else {
                    boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
                    Location departLoc = p.getLocation();
                    if (enableLightning && departLoc.getWorld() != null) {
                        departLoc.getWorld().strikeLightningEffect(departLoc);
                    }
                    p.teleport(target);
                    PlayerUtils.playTeleportEffects(target);
                    RunCommandUtils.runCommandOnSpawn(p);
                }
            }
        }
    }

    @EventHandler
    public void onMenuClose(InventoryCloseEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof BedMenuHolder holder)
                || holder.getType() != BedMenuHolder.MenuType.RESPAWN) {
            return;
        }

        Player p = (Player) e.getPlayer();
        PersistentDataContainer playerData = p.getPersistentDataContainer();
        boolean isDeathRespawn = holder.isDeathRespawn() || playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);

        if (!isDeathRespawn) {
            PlayerUtils.undoPropPlayer(p, false);
            return;
        }

        if (playerData.has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline() && p.getPersistentDataContainer().has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN)) {
                    openRespawnMenu(p, true);
                }
            }, 1L);
        }
    }
}