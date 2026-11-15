package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.BedsUtils;
import me.gabij.multiplebedspawn.utils.Keys;
import me.gabij.multiplebedspawn.utils.PlayerUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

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
            // Normalize to the HEAD block so TileState/UUID always matches BedsUtils
            Block bed = BedsUtils.checkIfIsBed(e.getBed());
            if (bed == null) {
                return;
            }

            PlayerBedsData playerBedsData = BedDataCache.get(player);
            String existingUUID = null;

            BlockState blockState = bed.getState();
            if (blockState instanceof TileState tileState) {
                PersistentDataContainer container = tileState.getPersistentDataContainer();
                if (container.has(Keys.UUID, PersistentDataType.STRING)) {
                    existingUUID = container.get(Keys.UUID, PersistentDataType.STRING);
                }
            }

            // If this bed is already registered to the player, skip re-registration
            if (existingUUID != null && playerBedsData.hasBed(existingUUID)) {
                player.setRespawnLocation(null, true);
                if (plugin.getConfig().getBoolean("disable-sleeping")) {
                    e.setCancelled(true);
                }
                return;
            }

            // Check exclusive-bed ownership before counting/registering
            if (existingUUID != null && plugin.getConfig().getBoolean("exclusive-bed")) {
                player.sendMessage(Component.text(plugin.getMessages("bed-already-has-owner"), NamedTextColor.RED));
                return;
            }

            int maxBeds = BedsUtils.getMaxNumberOfBeds(player);
            int playerBedsCount = PlayerUtils.getPlayerBedsCount(player);

            if (playerBedsCount < maxBeds) {
                String bedUUID = existingUUID != null ? existingUUID : UUID.randomUUID().toString();

                if (existingUUID == null && blockState instanceof TileState tileState) {
                    PersistentDataContainer container = tileState.getPersistentDataContainer();
                    container.set(Keys.UUID, PersistentDataType.STRING, bedUUID);
                    tileState.update();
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