package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.BedsUtils;
import me.gabij.multiplebedspawn.utils.PlayerUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBedEnterEvent;

import java.util.List;
import java.util.UUID;

public class PlayerGetsOnBedListener implements Listener {

    MultipleBedSpawn plugin;

    public PlayerGetsOnBedListener(MultipleBedSpawn plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerGetOnBed(PlayerBedEnterEvent e) {
        Player player = e.getPlayer();
        String world = player.getWorld().getName();
        List<String> denylist = plugin.getConfig().getStringList("denylist");
        List<String> allowlist = plugin.getConfig().getStringList("allowlist");
        boolean passLists = (!denylist.contains(world)) && (allowlist.contains(world) || allowlist.isEmpty());

        if (passLists) {
            Block bed = BedsUtils.checkIfIsBed(e.getBed());
            if (bed == null) {
                return;
            }

            PlayerBedsData playerBedsData = BedDataCache.get(player);

            // Prevent registering the same bed multiple times (coordinate-based check)
            String existingUUID = BedsUtils.findBedUUIDAt(playerBedsData, bed);
            if (existingUUID != null) {
                player.setRespawnLocation(null, true);
                if (plugin.getConfig().getBoolean("disable-sleeping")) {
                    e.setCancelled(true);
                }
                return;
            }

            // Check exclusive-bed ownership via Chunk PDC
            boolean exclusiveBed = plugin.getConfig().getBoolean("exclusive-bed");
            if (exclusiveBed) {
                String owner = BedsUtils.getExclusiveBedOwner(bed);
                if (owner != null && !owner.equals(player.getUniqueId().toString())) {
                    player.sendMessage(Component.text(plugin.getMessages("bed-already-has-owner"), NamedTextColor.RED));
                    return;
                }
            }

            int maxBeds = BedsUtils.getMaxNumberOfBeds(player);
            int playerBedsCount = PlayerUtils.getPlayerBedsCount(player, player.getWorld());

            if (playerBedsCount < maxBeds) {
                String bedUUID = UUID.randomUUID().toString();
                if (exclusiveBed) {
                    BedsUtils.setExclusiveBedOwner(bed, player.getUniqueId().toString());
                }

                playerBedsData.setNewBed(player, bed, bedUUID);
                BedDataCache.set(player, playerBedsData);
                player.sendMessage(MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(
                        plugin.getMessages("bed-registered-successfully-message")));
            } else {
                player.sendMessage(Component.text(plugin.getMessages("max-beds-message"), NamedTextColor.RED));
            }

            player.setRespawnLocation(null, true);
            if (plugin.getConfig().getBoolean("disable-sleeping")) {
                e.setCancelled(true);
            }
        }
    }
}