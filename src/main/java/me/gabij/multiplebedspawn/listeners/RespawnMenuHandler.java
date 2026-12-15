package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.BedData;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.BedsUtils;
import me.gabij.multiplebedspawn.utils.Keys;
import me.gabij.multiplebedspawn.utils.PlayerUtils;
import me.gabij.multiplebedspawn.utils.RunCommandUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static me.gabij.multiplebedspawn.utils.BedsUtils.checksIfBedExists;

public class RespawnMenuHandler implements Listener {

    static MultipleBedSpawn plugin;

    public RespawnMenuHandler(MultipleBedSpawn plugin) {
        RespawnMenuHandler.plugin = plugin;
    }

    public static void updateItens(Inventory gui, Player p) {
        if (!gui.getViewers().isEmpty()) {
            ItemStack[] itens = gui.getContents();
            boolean hasActiveCooldown = false;

            boolean disableWorld = plugin.getConfig().getBoolean("disable-bed-world-desc");
            boolean disableCoords = plugin.getConfig().getBoolean("disable-bed-coords-desc");
            String cdTextTemplate = plugin.getMessages("cooldown-text");

            for (ItemStack item : itens) {
                if (item != null && item.hasItemMeta()) {
                    ItemMeta item_meta = item.getItemMeta();
                    PersistentDataContainer data = item_meta.getPersistentDataContainer();

                    if (data.has(Keys.COOLDOWN, PersistentDataType.LONG)
                            && data.has(Keys.UUID, PersistentDataType.STRING)) {

                        long cooldown = data.get(Keys.COOLDOWN, PersistentDataType.LONG);
                        List<Component> lore = item_meta.lore();

                        int optionsCount = 3;
                        if (disableWorld) optionsCount--;
                        if (disableCoords) optionsCount--;

                        if (cooldown > System.currentTimeMillis()) {
                            hasActiveCooldown = true;
                            long sec = (cooldown - System.currentTimeMillis()) / 1000;
                            String seconds = Long.toString(sec);
                            if (lore == null) {
                                lore = new ArrayList<>();
                            }
                            Component cdComp = MultipleBedSpawn.LEGACY_SERIALIZER.deserialize("&6&l" + cdTextTemplate.replace("{1}", seconds));
                            if (lore.size() > optionsCount) {
                                lore.set(optionsCount, cdComp);
                            } else {
                                lore.add(cdComp);
                            }
                        } else {
                            if (lore != null && lore.size() > optionsCount) {
                                lore.remove(optionsCount);
                            }
                        }

                        item_meta.lore(lore);
                        item.setItemMeta(item_meta);
                    }
                }
            }

            if (hasActiveCooldown) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> updateItens(gui, p), 10L);
            }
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

        // On death respawn with 0 beds, fall back safely to spawn without opening GUI
        if (isDeathRespawn && playerBedsCount <= 0) {
            Location fallback = PlayerUtils.getPlayerRespawnLoc(p);
            PlayerUtils.undoPropPlayer(p);
            if (fallback == null || !PlayerUtils.isInsideWorldBorder(fallback)) {
                fallback = PlayerUtils.getSafeZeroSpawn(p.getWorld());
            }
            p.teleport(fallback);
            return;
        }

        // Open menu (for Magic Mirror, opens even with 0 beds so player can still pick SPAWN)
        PlayerUtils.setPropPlayer(p, isDeathRespawn);

        int bedCount = playerBedsCount + 1;
        int invSize = Math.min(54, ((bedCount + 8) / 9) * 9);
        Inventory gui = Bukkit.createInventory(p, invSize,
                MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(plugin.getMessages("menu-title")));

        HashMap<String, BedData> beds = playerBedsData.getPlayerBedData();
        boolean linkWorlds = plugin.getConfig().getBoolean("link-worlds");
        String currentWorldName = targetWorld != null ? targetWorld.getName() : p.getWorld().getName();
        boolean disableWorld = plugin.getConfig().getBoolean("disable-bed-world-desc");
        boolean disableCoords = plugin.getConfig().getBoolean("disable-bed-coords-desc");
        String defaultNameTemplate = plugin.getMessages("default-bed-name");

        AtomicBoolean hasCooldown = new AtomicBoolean(false);
        AtomicInteger cont = new AtomicInteger(1);
        beds.forEach((uuid, bed) -> {
            if (!linkWorlds && !bed.getBedWorld().equalsIgnoreCase(currentWorldName)) {
                return;
            }

            ItemStack item = new ItemStack(bed.getBedMaterial(), 1);
            ItemMeta item_meta = item.getItemMeta();
            String bedName = defaultNameTemplate.replace("{1}", cont.toString());
            Component nameComp = MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(bed.getBedName() != null ? bed.getBedName() : bedName);
            item_meta.displayName(nameComp);

            PersistentDataContainer data = item_meta.getPersistentDataContainer();

            List<Component> lore = new ArrayList<>();
            if (!disableWorld) {
                lore.add(Component.text(bed.getBedWorld().toUpperCase(), NamedTextColor.DARK_PURPLE));
            }
            String[] location = PlayerUtils.splitThree(bed.getBedCoords());
            if (!disableCoords) {
                String locText = "X: " + location[0].substring(0, location[0].length() - 2) +
                        " Y: " + location[1].substring(0, location[1].length() - 2) +
                        " Z: " + location[2].substring(0, location[2].length() - 2);
                lore.add(Component.text(locText, NamedTextColor.GRAY));
            }

            World world = Bukkit.getWorld(bed.getBedWorld());
            if (world != null) {
                int bx = (int) Double.parseDouble(location[0]);
                int by = (int) Double.parseDouble(location[1]);
                int bz = (int) Double.parseDouble(location[2]);
                org.bukkit.block.Biome biome = world.getBiome(bx, by, bz);
                Component biomeComp = Component.text("Biome: ", NamedTextColor.GOLD)
                        .append(Component.text(BedsUtils.formatBiomeName(biome.getKey().getKey()), NamedTextColor.GREEN));
                lore.add(biomeComp);
            }

            if (bed.getBedCooldown() > 0L) {
                long cooldown = bed.getBedCooldown();
                if (cooldown > System.currentTimeMillis()) {
                    hasCooldown.set(true);
                    data.set(Keys.COOLDOWN, PersistentDataType.LONG, cooldown);
                } else {
                    bed.setBedCooldown(0L);
                }
            }

            data.set(Keys.UUID, PersistentDataType.STRING, uuid);
            data.set(Keys.LOCATION, PersistentDataType.STRING, bed.getBedCoords());
            data.set(Keys.WORLD, PersistentDataType.STRING, bed.getBedWorld());

            item_meta.lore(lore);
            item.setItemMeta(item_meta);
            gui.addItem(item);
            cont.getAndIncrement();
        });

        if (hasCooldown.get()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> updateItens(gui, p), 10L);
        }

        ItemStack item = new ItemStack(Material.GRASS_BLOCK, 1);
        ItemMeta item_meta = item.getItemMeta();
        item_meta.displayName(Component.text("SPAWN", NamedTextColor.YELLOW));
        item.setItemMeta(item_meta);
        gui.setItem(invSize - 1, item);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && p.getPersistentDataContainer().has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)) {
                p.openInventory(gui);
            }
        });
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        String viewTitle = PlainTextComponentSerializer.plainText().serialize(e.getView().title());
        String menuTitle = PlainTextComponentSerializer.plainText().serialize(MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(plugin.getMessages("menu-title")));

        if (viewTitle.equalsIgnoreCase(menuTitle)) {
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
            // Explicitly distinguish genuine death respawn from Magic Mirror warp
            boolean isDeathRespawn = playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);
            PlayerBedsData playerBedsData = BedDataCache.get(p);
            int invSize = e.getView().getTopInventory().getSize();
            int index = e.getSlot();

            if (clicked.getType().toString().toLowerCase().contains("bed")) {
                ItemMeta item_meta = clicked.getItemMeta();
                PersistentDataContainer data = item_meta.getPersistentDataContainer();

                // Check cooldown before closing GUI or initiating windup
                if (PlayerUtils.isBedOnCooldown(data)) {
                    return;
                }

                String[] bedCoord = PlayerUtils.splitThree(data.get(Keys.LOCATION, PersistentDataType.STRING));
                String worldName = data.get(Keys.WORLD, PersistentDataType.STRING);
                World bedWorld = Bukkit.getWorld(worldName);
                Location location = new Location(bedWorld, Double.parseDouble(bedCoord[0]),
                        Double.parseDouble(bedCoord[1]), Double.parseDouble(bedCoord[2]));
                String uuid = data.get(Keys.UUID, PersistentDataType.STRING);

                // Prevent teleporting outside the world border
                if (!PlayerUtils.isInsideWorldBorder(location)) {
                    p.sendMessage(Component.text("That bed is outside the world border!", NamedTextColor.RED));
                    return;
                }

                if (checksIfBedExists(location, p, uuid, true)) {
                    if (isDeathRespawn) {
                        // Death Respawn: Instantaneous, no Magic Mirror windup or effects
                        PlayerUtils.teleportPlayer(p, data, playerData, playerBedsData, uuid, false);
                    } else {
                        // Magic Mirror: Restore Survival movement and start windup
                        int windup = plugin.getConfig().getInt("magic-mirror.windup", 3);
                        PlayerUtils.undoPropPlayer(p);
                        final PlayerBedsData finalBedsData = playerBedsData;

                        if (windup > 0) {
                            MagicMirrorListener.startWarp(p, () -> {
                                boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
                                Location departLoc = p.getLocation();
                                if (enableLightning && departLoc.getWorld() != null) {
                                    departLoc.getWorld().strikeLightningEffect(departLoc);
                                }
                                PlayerUtils.teleportPlayer(p, data, p.getPersistentDataContainer(), finalBedsData, uuid, true);
                            });
                        } else {
                            boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
                            Location departLoc = p.getLocation();
                            if (enableLightning && departLoc.getWorld() != null) {
                                departLoc.getWorld().strikeLightningEffect(departLoc);
                            }
                            PlayerUtils.teleportPlayer(p, data, playerData, finalBedsData, uuid, true);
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
                World world = p.getWorld();
                Location target = PlayerUtils.getSafeZeroSpawn(world);

                if (isDeathRespawn) {
                    // Death Respawn: Instantaneous teleport to 0, 0 with no Magic Mirror effects
                    PlayerUtils.undoPropPlayer(p);
                    p.teleport(target);
                    RunCommandUtils.runCommandOnSpawn(p);
                } else {
                    // Magic Mirror: Restore Survival movement and run windup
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
    }

    @EventHandler
    public void onMenuClose(InventoryCloseEvent e) {
        String viewTitle = PlainTextComponentSerializer.plainText().serialize(e.getView().title());
        String menuTitle = PlainTextComponentSerializer.plainText().serialize(MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(plugin.getMessages("menu-title")));

        if (viewTitle.equalsIgnoreCase(menuTitle)) {
            Player p = (Player) e.getPlayer();
            PersistentDataContainer playerData = p.getPersistentDataContainer();
            boolean isDeathRespawn = playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);

            if (!isDeathRespawn) {
                // Magic Mirror closed via ESC: restore normal Survival state without re-closing inventory
                PlayerUtils.undoPropPlayer(p, false);
                return;
            }

            // Genuine death respawn closed via ESC before choosing: safely re-open 1 tick later
            if (playerData.has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline() && p.getPersistentDataContainer().has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN)) {
                        openRespawnMenu(p, true);
                    }
                }, 1L);
            }
        }
    }
}