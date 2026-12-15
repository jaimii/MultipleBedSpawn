package me.gabij.multiplebedspawn.utils;

import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.BedData;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static me.gabij.multiplebedspawn.utils.BedsUtils.checksIfBedExists;

public class PlayerUtils {

    static MultipleBedSpawn plugin = MultipleBedSpawn.getInstance();

    public static String[] splitThree(String str) {
        if (str == null) return new String[]{"0", "0", "0"};
        int first = str.indexOf(':');
        int second = str.indexOf(':', first + 1);
        if (first == -1 || second == -1) {
            return str.split(":");
        }
        return new String[]{
                str.substring(0, first),
                str.substring(first + 1, second),
                str.substring(second + 1)
        };
    }

    public static String[] splitFour(String str) {
        if (str == null) return new String[]{"world", "0", "0", "0"};
        int first = str.indexOf(':');
        int second = str.indexOf(':', first + 1);
        int third = str.indexOf(':', second + 1);
        if (first == -1 || second == -1 || third == -1) {
            return str.split(":");
        }
        return new String[]{
                str.substring(0, first),
                str.substring(first + 1, second),
                str.substring(second + 1, third),
                str.substring(third + 1)
        };
    }

    public static String locationToString(Location loc) {
        return loc.getWorld().getName() + ":" + loc.getX() + ":" + loc.getY() + ":" + loc.getZ();
    }

    public static Location stringToLocation(String locString) {
        String[] loc = splitFour(locString);
        World world = Bukkit.getWorld(loc[0]);
        if (world == null) return null;
        return new Location(world, Double.parseDouble(loc[1]), Double.parseDouble(loc[2]),
                Double.parseDouble(loc[3]));
    }

    public static boolean isInsideWorldBorder(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        return loc.getWorld().getWorldBorder().isInside(loc);
    }

    public static Location getSafeZeroSpawn(World world) {
        WorldBorder border = world.getWorldBorder();
        int x = 0;
        int z = 0;
        if (!border.isInside(new Location(world, 0.5, 64.0, 0.5))) {
            Location center = border.getCenter();
            x = center.getBlockX();
            z = center.getBlockZ();
        }
        int spawnY = world.getHighestBlockYAt(x, z);
        if (spawnY < world.getMinHeight()) {
            spawnY = 64;
        } else {
            spawnY += 1;
        }
        return new Location(world, x + 0.5, spawnY, z + 0.5);
    }

    public static boolean isBedOnCooldown(PersistentDataContainer itemData) {
        if (itemData.has(Keys.COOLDOWN, PersistentDataType.LONG)
                && itemData.has(Keys.UUID, PersistentDataType.STRING)) {
            long cooldown = itemData.get(Keys.COOLDOWN, PersistentDataType.LONG);
            return cooldown > System.currentTimeMillis();
        }
        return false;
    }

    public static void playTeleportEffects(Location loc) {
        if (loc != null && loc.getWorld() != null) {
            World world = loc.getWorld();
            boolean enableParticles = plugin.getConfig().getBoolean("magic-mirror.enable-particles", true);
            boolean enableSounds = plugin.getConfig().getBoolean("magic-mirror.enable-sounds", true);
            boolean enableLightning = plugin.getConfig().getBoolean("magic-mirror.enable-lightning", true);
            float volume = Math.clamp((float) plugin.getConfig().getDouble("magic-mirror.sound-effects-volume", 1.0), 0.0f, 1.0f);

            if (enableLightning) {
                world.strikeLightningEffect(loc);
            }
            if (enableParticles) {
                world.spawnParticle(Particle.PORTAL, loc.clone().add(0, 1, 0), 100, 0.5, 1.0, 0.5, 0.2);
                world.spawnParticle(Particle.GLOW, loc.clone().add(0, 1, 0), 50, 0.5, 1.0, 0.5, 0.1);
            }
            if (enableSounds) {
                world.playSound(loc, Sound.ITEM_CHORUS_FRUIT_TELEPORT, SoundCategory.PLAYERS, volume, 1.2f);
                world.playSound(loc, Sound.BLOCK_BELL_USE, SoundCategory.PLAYERS, volume * 0.8f, 1.5f);
            }
        }
    }

    public static void setPropPlayer(Player p) {
        boolean isDeathRespawn = p.getPersistentDataContainer().has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN);
        setPropPlayer(p, isDeathRespawn);
    }

    public static void setPropPlayer(Player p, boolean isDeathRespawn) {
        PersistentDataContainer playerData = p.getPersistentDataContainer();
        if (!playerData.has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)) {
            playerData.set(Keys.HAS_PROP, PersistentDataType.BOOLEAN, true);
            playerData.set(Keys.LAST_WALKSPEED, PersistentDataType.FLOAT, p.getWalkSpeed());
            p.setWalkSpeed(0f);

            if (isDeathRespawn) {
                // Genuine Death Respawn: Spectator mode in the sky
                p.setInvulnerable(true);
                p.setFallDistance(0f);

                playerData.set(Keys.IS_INVISIBLE, PersistentDataType.BOOLEAN, p.isInvisible());
                p.setInvisible(true);

                playerData.set(Keys.CAN_PICKUP_ITEMS, PersistentDataType.BOOLEAN, p.getCanPickupItems());
                p.setCanPickupItems(false);

                playerData.set(Keys.LAST_GAMEMODE, PersistentDataType.STRING, p.getGameMode().name());
                p.setGameMode(GameMode.SPECTATOR);

                playerData.set(Keys.ALLOW_FLY, PersistentDataType.BOOLEAN, p.getAllowFlight());
                p.setAllowFlight(true);
                p.setFlying(true);
            } else {
                // Magic Mirror (Alive): Remain in Survival, vulnerable, but immobilized
                p.setInvulnerable(false);
                playerData.set(Keys.CAN_PICKUP_ITEMS, PersistentDataType.BOOLEAN, p.getCanPickupItems());
                p.setCanPickupItems(false);

                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 72000, 255, false, false, false));
                p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 72000, 200, false, false, false));
            }
        }
    }

    public static void undoPropPlayer(Player p) {
        undoPropPlayer(p, true);
    }

    public static void undoPropPlayer(Player p, boolean closeInventory) {
        PersistentDataContainer playerData = p.getPersistentDataContainer();
        if (playerData.has(Keys.HAS_PROP, PersistentDataType.BOOLEAN)
                || playerData.has(Keys.IS_RESPAWNING, PersistentDataType.BOOLEAN)) {

            playerData.remove(Keys.HAS_PROP);
            playerData.remove(Keys.IS_RESPAWNING);
            playerData.remove(Keys.SPAWN_LOC);

            p.removePotionEffect(PotionEffectType.SLOWNESS);
            p.removePotionEffect(PotionEffectType.JUMP_BOOST);
            p.setInvulnerable(false);
            p.setFallDistance(0f);

            if (playerData.has(Keys.IS_INVISIBLE, PersistentDataType.BOOLEAN)) {
                p.setInvisible(playerData.get(Keys.IS_INVISIBLE, PersistentDataType.BOOLEAN));
                playerData.remove(Keys.IS_INVISIBLE);
            } else {
                p.setInvisible(false);
            }

            if (playerData.has(Keys.CAN_PICKUP_ITEMS, PersistentDataType.BOOLEAN)) {
                p.setCanPickupItems(playerData.get(Keys.CAN_PICKUP_ITEMS, PersistentDataType.BOOLEAN));
                playerData.remove(Keys.CAN_PICKUP_ITEMS);
            } else {
                p.setCanPickupItems(true);
            }

            if (playerData.has(Keys.LAST_WALKSPEED, PersistentDataType.FLOAT)) {
                p.setWalkSpeed(playerData.get(Keys.LAST_WALKSPEED, PersistentDataType.FLOAT));
                playerData.remove(Keys.LAST_WALKSPEED);
            } else {
                p.setWalkSpeed(0.2f);
            }

            if (playerData.has(Keys.LAST_GAMEMODE, PersistentDataType.STRING)) {
                String gmName = playerData.get(Keys.LAST_GAMEMODE, PersistentDataType.STRING);
                try {
                    p.setGameMode(GameMode.valueOf(gmName));
                } catch (Exception e) {
                    p.setGameMode(GameMode.SURVIVAL);
                }
                playerData.remove(Keys.LAST_GAMEMODE);
            }

            if (playerData.has(Keys.ALLOW_FLY, PersistentDataType.BOOLEAN)) {
                boolean prevAllowFly = playerData.get(Keys.ALLOW_FLY, PersistentDataType.BOOLEAN);
                p.setAllowFlight(prevAllowFly);
                if (!prevAllowFly) {
                    p.setFlying(false);
                }
                playerData.remove(Keys.ALLOW_FLY);
            }

            if (closeInventory) {
                p.closeInventory();
            }
        }
    }

    public static void teleportPlayer(Player p, PersistentDataContainer data, PersistentDataContainer playerData,
                                      PlayerBedsData playerBedsData, String uuid) {
        teleportPlayer(p, data, playerData, playerBedsData, uuid, false);
    }

    public static void teleportPlayer(Player p, PersistentDataContainer data, PersistentDataContainer playerData,
                                      PlayerBedsData playerBedsData, String uuid, boolean playMagicMirrorEffects) {
        if (isBedOnCooldown(data)) {
            return;
        }

        HashMap<String, BedData> beds = playerBedsData.getPlayerBedData();
        BedData targetBed = beds.get(uuid);
        if (targetBed == null) {
            undoPropPlayer(p);
            return;
        }

        World world = Bukkit.getWorld(targetBed.getBedWorld());
        if (world == null) {
            undoPropPlayer(p);
            return;
        }

        String[] loc = splitThree(targetBed.getBedSpawnCoords());
        Location locSpawn = new Location(world, Double.parseDouble(loc[0]), Double.parseDouble(loc[1]),
                Double.parseDouble(loc[2]));

        undoPropPlayer(p);

        if (!p.hasPermission("multiplebedspawn.skipcooldown")) {
            targetBed.setBedCooldown(
                    System.currentTimeMillis() + (plugin.getConfig().getLong("bed-cooldown") * 1000));
        }
        BedDataCache.set(p, playerBedsData);

        p.teleport(locSpawn);
        if (playMagicMirrorEffects) {
            playTeleportEffects(locSpawn);
        }
    }

    public static Location getPlayerRespawnLoc(Player p) {
        Location loc = p.getLocation();
        PersistentDataContainer playerData = p.getPersistentDataContainer();
        if (playerData.has(Keys.SPAWN_LOC, PersistentDataType.STRING)) {
            Location playerRespawnLocation = stringToLocation(
                    playerData.get(Keys.SPAWN_LOC, PersistentDataType.STRING));
            if (playerRespawnLocation != null) {
                loc = playerRespawnLocation;
            }
        }
        return loc;
    }

    public static Integer getPlayerBedsCount(Player p) {
        return getPlayerBedsCount(p, getPlayerRespawnLoc(p).getWorld());
    }

    public static Integer getPlayerBedsCount(Player p, World targetWorld) {
        PlayerBedsData playerBedsData = BedDataCache.get(p);
        int playerBedsCount = 0;
        if (playerBedsData != null && playerBedsData.getPlayerBedData() != null) {
            HashMap<String, BedData> beds = playerBedsData.getPlayerBedData();
            String worldName = targetWorld != null ? targetWorld.getName() : p.getWorld().getName();
            boolean linkWorlds = plugin.getConfig().getBoolean("link-worlds");

            playerBedsCount = beds.size();
            List<String> uuids = new ArrayList<>(beds.keySet());
            for (String uuid : uuids) {
                BedData bedData = beds.get(uuid);
                if (bedData == null) continue;

                if (!linkWorlds && !bedData.getBedWorld().equalsIgnoreCase(worldName)) {
                    playerBedsCount--;
                    continue;
                }

                String[] location = splitThree(bedData.getBedCoords());
                String bedWorld = bedData.getBedWorld();
                Location bedLoc = new Location(Bukkit.getWorld(bedWorld), Double.parseDouble(location[0]),
                        Double.parseDouble(location[1]), Double.parseDouble(location[2]));
                if (!checksIfBedExists(bedLoc, p, uuid)) {
                    playerBedsCount--;
                }
            }
        }
        return Math.max(0, playerBedsCount);
    }
}