package me.gabij.multiplebedspawn.listeners;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.utils.Keys;
import me.gabij.multiplebedspawn.utils.PlayerUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerRespawnEvent.RespawnReason;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public class PlayerRespawnListener implements Listener {
    static MultipleBedSpawn plugin;

    public PlayerRespawnListener(MultipleBedSpawn plugin) {
        PlayerRespawnListener.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent e) {
        // Only intercept genuine death respawns (ignores END_PORTAL, PLUGIN, etc.)
        if (e.getRespawnReason() != RespawnReason.DEATH) {
            return;
        }

        World world = e.getRespawnLocation().getWorld();
        if (world == null || world.getEnvironment() == Environment.NETHER || world.getEnvironment() == Environment.THE_END) {
            return;
        }

        String worldName = world.getName();
        List<String> denylist = plugin.getConfig().getStringList("denylist");
        List<String> allowlist = plugin.getConfig().getStringList("allowlist");
        boolean passLists = (!denylist.contains(worldName)) && (allowlist.contains(worldName) || allowlist.isEmpty());

        if (!passLists) {
            return;
        }

        Player p = e.getPlayer();

        // Fast path: if the player has no valid beds, do not hijack their respawn location at all
        int bedCount = PlayerUtils.getPlayerBedsCount(p, world);
        if (bedCount <= 0) {
            PersistentDataContainer playerData = p.getPersistentDataContainer();
            playerData.remove(Keys.IS_RESPAWNING);
            playerData.remove(Keys.SPAWN_LOC);
            return;
        }

        PersistentDataContainer playerData = p.getPersistentDataContainer();
        Location originalRespawnLoc = e.getRespawnLocation();

        // Store fallback spawn location and explicitly flag as a genuine death respawn
        playerData.set(Keys.SPAWN_LOC, PersistentDataType.STRING, PlayerUtils.locationToString(originalRespawnLoc));
        playerData.set(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN, true);

        // Place holding location safely inside the world border high above 0, 0
        WorldBorder border = world.getWorldBorder();
        Location tempRespawnLoc = new Location(world, 0.5, 300.0, 0.5);
        if (!border.isInside(tempRespawnLoc)) {
            Location center = border.getCenter();
            tempRespawnLoc = new Location(world, center.getX(), 300.0, center.getZ());
        }
        e.setRespawnLocation(tempRespawnLoc);

        // Wait 1 tick so the client finishes processing the respawn packet before applying Spectator & opening GUI
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && p.getPersistentDataContainer().has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN)) {
                RespawnMenuHandler.openRespawnMenu(p, true);
            }
        }, 1L);
    }
}