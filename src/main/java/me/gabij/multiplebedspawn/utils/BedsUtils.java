package me.gabij.multiplebedspawn.utils;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.BedData;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BedsUtils {
    static MultipleBedSpawn plugin = MultipleBedSpawn.getInstance();
    private static final Map<String, String> BIOME_CACHE = new ConcurrentHashMap<>();

    public static String formatBiomeName(String rawKey) {
        if (rawKey == null || rawKey.isEmpty()) return "Unknown";
        return BIOME_CACHE.computeIfAbsent(rawKey, key -> {
            String[] parts = key.split("_");
            StringBuilder sb = new StringBuilder();
            for (String part : parts) {
                if (part.isEmpty()) continue;
                sb.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1).toLowerCase())
                        .append(" ");
            }
            return sb.toString().trim();
        });
    }

    public static Component formatBedName(String customName, String defaultName) {
        if (customName != null && !customName.isEmpty()) {
            return MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(customName)
                    .colorIfAbsent(NamedTextColor.BLUE)
                    .decorationIfAbsent(TextDecoration.BOLD, TextDecoration.State.TRUE)
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
        return Component.text(defaultName, NamedTextColor.BLUE, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
    }

    public static NamespacedKey getChunkBedOwnerKey(int x, int y, int z) {
        return new NamespacedKey(plugin, "bed_" + x + "_" + y + "_" + z);
    }

    public static String getExclusiveBedOwner(Block headBed) {
        if (headBed == null) return null;
        PersistentDataContainer chunkPdc = headBed.getChunk().getPersistentDataContainer();
        return chunkPdc.get(getChunkBedOwnerKey(headBed.getX(), headBed.getY(), headBed.getZ()), PersistentDataType.STRING);
    }

    public static void setExclusiveBedOwner(Block headBed, String ownerUuid) {
        if (headBed == null) return;
        PersistentDataContainer chunkPdc = headBed.getChunk().getPersistentDataContainer();
        chunkPdc.set(getChunkBedOwnerKey(headBed.getX(), headBed.getY(), headBed.getZ()), PersistentDataType.STRING, ownerUuid);
    }

    public static void removeExclusiveBedOwner(Block headBed) {
        if (headBed == null) return;
        PersistentDataContainer chunkPdc = headBed.getChunk().getPersistentDataContainer();
        chunkPdc.remove(getChunkBedOwnerKey(headBed.getX(), headBed.getY(), headBed.getZ()));
    }

    // Single getBlockData() call + cached primitive integer comparisons
    public static String findBedUUIDAt(PlayerBedsData playerBedsData, Block bedBlock) {
        if (playerBedsData == null || playerBedsData.getPlayerBedData() == null || bedBlock == null) {
            return null;
        }
        BlockData blockData = bedBlock.getBlockData();
        if (!(blockData instanceof Bed bedPart)) {
            return null;
        }

        Block headBed;
        Block footBed;
        if (bedPart.getPart() == Bed.Part.FOOT) {
            footBed = bedBlock;
            headBed = bedBlock.getRelative(bedPart.getFacing());
        } else {
            headBed = bedBlock;
            footBed = bedBlock.getRelative(bedPart.getFacing().getOppositeFace());
        }

        String worldName = headBed.getWorld().getName();
        int headX = headBed.getX();
        int headY = headBed.getY();
        int headZ = headBed.getZ();
        int footX = footBed.getX();
        int footY = footBed.getY();
        int footZ = footBed.getZ();

        for (Map.Entry<String, BedData> entry : playerBedsData.getPlayerBedData().entrySet()) {
            BedData bedData = entry.getValue();
            if (bedData == null || !bedData.getBedWorld().equalsIgnoreCase(worldName)) {
                continue;
            }
            int bx = bedData.getBlockX();
            int by = bedData.getBlockY();
            int bz = bedData.getBlockZ();

            if ((bx == headX && by == headY && bz == headZ) || (bx == footX && by == footY && bz == footZ)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static void removePlayerBed(String bedUUID, Player p) {
        PlayerBedsData playerBedsData = BedDataCache.get(p);
        HashMap<String, BedData> beds = playerBedsData.getPlayerBedData();
        BedData bedData = beds.get(bedUUID);
        if (bedData != null) {
            playerBedsData.removeBed(bedUUID);
            BedDataCache.set(p, playerBedsData);

            if (plugin.getConfig().getBoolean("exclusive-bed")) {
                World world = Bukkit.getWorld(bedData.getBedWorld());
                if (world != null) {
                    int bx = bedData.getBlockX();
                    int by = bedData.getBlockY();
                    int bz = bedData.getBlockZ();
                    if (world.isChunkLoaded(bx >> 4, bz >> 4)) {
                        Block bed = checkIfIsBed(world.getBlockAt(bx, by, bz));
                        if (bed != null) {
                            String owner = getExclusiveBedOwner(bed);
                            if (p.getUniqueId().toString().equals(owner)) {
                                removeExclusiveBedOwner(bed);
                            }
                        } else {
                            world.getChunkAt(bx >> 4, bz >> 4).getPersistentDataContainer()
                                    .remove(getChunkBedOwnerKey(bx, by, bz));
                        }
                    }
                }
            }
        }
    }

    public static boolean checksIfBedExists(Location locBed, Player p, String bedUUID) {
        return checksIfBedExists(locBed, p, bedUUID, false);
    }

    public static boolean checksIfBedExists(Location locBed, Player p, String bedUUID, boolean forceLoad) {
        if (locBed == null) {
            removePlayerBed(bedUUID, p);
            return false;
        }
        return checksIfBedExists(locBed.getWorld(), locBed.getBlockX(), locBed.getBlockY(), locBed.getBlockZ(), p, bedUUID, forceLoad);
    }

    // Zero-allocation primitive coordinate check
    public static boolean checksIfBedExists(World world, int bx, int by, int bz, Player p, String bedUUID, boolean forceLoad) {
        if (world == null) {
            removePlayerBed(bedUUID, p);
            return false;
        }

        int chunkX = bx >> 4;
        int chunkZ = bz >> 4;

        if (!world.isChunkGenerated(chunkX, chunkZ)) {
            removePlayerBed(bedUUID, p);
            String msg = plugin.getMessages("bed-no-longer-exists");
            if (msg == null || msg.isEmpty()) {
                msg = "One of your beds no longer exists (it may have been deleted or trimmed).";
            }
            p.sendMessage(MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(msg).color(NamedTextColor.RED));
            return false;
        }

        if (!forceLoad && !world.isChunkLoaded(chunkX, chunkZ)) {
            return true;
        }

        Block bed = checkIfIsBed(world.getBlockAt(bx, by, bz));
        if (bed == null) {
            removePlayerBed(bedUUID, p);
            return false;
        }

        if (plugin.getConfig().getBoolean("exclusive-bed")) {
            String owner = getExclusiveBedOwner(bed);
            if (owner != null && !owner.equals(p.getUniqueId().toString())) {
                removePlayerBed(bedUUID, p);
                return false;
            }
        }

        return true;
    }

    public static Block checkIfIsBed(Block block) {
        if (block != null && block.getBlockData() instanceof Bed bedPart) {
            if (bedPart.getPart() == Bed.Part.FOOT) {
                block = block.getRelative(bedPart.getFacing());
            }
            return block;
        }
        return null;
    }

    public static int getMaxNumberOfBeds(Player player) {
        int maxBeds = plugin.getConfig().getInt("max-beds");
        int maxBedsByPerms = 0;
        if (player.hasPermission("multiplebedspawn.maxcount")) {
            for (PermissionAttachmentInfo perm : player.getEffectivePermissions()) {
                String permName = perm.getPermission();
                if (permName.startsWith("multiplebedspawn.maxcount.") && perm.getValue()) {
                    String maxCount = permName.substring("multiplebedspawn.maxcount.".length()).trim();
                    try {
                        int max = Integer.parseInt(maxCount);
                        if (max > 53) {
                            plugin.getLogger().warning("Permission " + permName + " defaulted to 53.");
                            max = 53;
                        }
                        if (max > maxBedsByPerms) {
                            maxBedsByPerms = max;
                        }
                    } catch (Exception ignored) {}
                }
            }
        }
        if (maxBeds > 53) {
            maxBeds = 53;
        }
        return maxBedsByPerms > 0 ? maxBedsByPerms : maxBeds;
    }
}