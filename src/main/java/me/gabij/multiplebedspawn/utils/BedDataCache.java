package me.gabij.multiplebedspawn.utils;

import me.gabij.multiplebedspawn.models.BedData;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BedDataCache {
    private static final Map<UUID, PlayerBedsData> CACHE = new ConcurrentHashMap<>();

    public static PlayerBedsData get(Player player) {
        return CACHE.computeIfAbsent(player.getUniqueId(), uuid -> {
            PersistentDataContainer pdc = player.getPersistentDataContainer();
            if (pdc.has(Keys.BEDS, Keys.BEDS_TYPE)) {
                PlayerBedsData data = pdc.get(Keys.BEDS, Keys.BEDS_TYPE);
                if (data != null) {
                    if (deduplicateBeds(data)) {
                        pdc.set(Keys.BEDS, Keys.BEDS_TYPE, data);
                    }
                    return data;
                }
            }
            return new PlayerBedsData();
        });
    }

    public static void set(Player player, PlayerBedsData data) {
        CACHE.put(player.getUniqueId(), data);
        player.getPersistentDataContainer().set(Keys.BEDS, Keys.BEDS_TYPE, data);
    }

    public static void invalidate(UUID uuid) {
        CACHE.remove(uuid);
    }

    private static boolean deduplicateBeds(PlayerBedsData data) {
        HashMap<String, BedData> beds = data.getPlayerBedData();
        if (beds == null || beds.size() <= 1) return false;

        Map<String, String> coordToBestUuid = new HashMap<>();
        List<String> toRemove = new ArrayList<>();

        for (Map.Entry<String, BedData> entry : beds.entrySet()) {
            String uuid = entry.getKey();
            BedData bed = entry.getValue();
            if (bed == null || bed.getBedWorld() == null || bed.getBedCoords() == null) {
                toRemove.add(uuid);
                continue;
            }
            String[] coords = PlayerUtils.splitThree(bed.getBedCoords());
            String normalizedKey = bed.getBedWorld().toLowerCase() + ":"
                    + (int) Double.parseDouble(coords[0]) + ":"
                    + (int) Double.parseDouble(coords[1]) + ":"
                    + (int) Double.parseDouble(coords[2]);

            if (coordToBestUuid.containsKey(normalizedKey)) {
                String existingUuid = coordToBestUuid.get(normalizedKey);
                BedData existingBed = beds.get(existingUuid);
                if (existingBed.getBedName() == null && bed.getBedName() != null) {
                    toRemove.add(existingUuid);
                    coordToBestUuid.put(normalizedKey, uuid);
                } else {
                    toRemove.add(uuid);
                }
            } else {
                coordToBestUuid.put(normalizedKey, uuid);
            }
        }

        if (toRemove.isEmpty()) return false;
        for (String uuid : toRemove) {
            beds.remove(uuid);
        }
        return true;
    }
}