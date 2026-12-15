package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.Keys;
import me.gabij.multiplebedspawn.utils.PlayerUtils;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

public class PlayerJoinListener implements Listener {
    MultipleBedSpawn plugin;

    public PlayerJoinListener(MultipleBedSpawn plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoinEvent(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        PersistentDataContainer playerData = p.getPersistentDataContainer();

        // Only teleport to fallback spawn if the player disconnected while stuck in the death-respawn sky screen
        boolean wasRespawning = playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);
        Location fallbackLocation = null;

        if (wasRespawning && playerData.has(Keys.SPAWN_LOC, PersistentDataType.STRING)) {
            fallbackLocation = PlayerUtils.stringToLocation(playerData.get(Keys.SPAWN_LOC, PersistentDataType.STRING));
        }

        // Always clean up any orphaned SPAWN_LOC / IS_RESPAWNING / HAS_PROP keys
        playerData.remove(Keys.SPAWN_LOC);
        PlayerUtils.undoPropPlayer(p, false);

        if (wasRespawning) {
            if (fallbackLocation == null || !PlayerUtils.isInsideWorldBorder(fallbackLocation)) {
                fallbackLocation = PlayerUtils.getSafeZeroSpawn(p.getWorld());
            }
            p.teleport(fallbackLocation);
        }
    }

    @EventHandler
    public void onPlayerQuitEvent(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        PersistentDataContainer playerData = p.getPersistentDataContainer();

        // If player disconnects while immobilized in the Magic Mirror GUI (not death respawn), restore them immediately
        if (!playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN)
                && playerData.has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)) {
            PlayerUtils.undoPropPlayer(p, false);
        }

        BedDataCache.invalidate(p.getUniqueId());
    }
}