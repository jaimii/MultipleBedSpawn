package me.gabij.multiplebedspawn.models;

import me.gabij.multiplebedspawn.utils.PlayerUtils;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.io.Serializable;

public class BedData implements Serializable {
    private static final long serialVersionUID = -4751385549566406619L;

    private String bedName;
    private Material bedMaterial;
    private String bedCoords;
    private String bedSpawnCoords;
    private String bedWorld;
    private long bedCooldown = 0;

    // Transient cached coordinates (ignored by Java serialization for 100% backward compatibility)
    private transient boolean blockCoordsParsed;
    private transient int blockX;
    private transient int blockY;
    private transient int blockZ;

    private transient boolean spawnCoordsParsed;
    private transient double spawnX;
    private transient double spawnY;
    private transient double spawnZ;

    public BedData(Block bed, Player p) {
        Location bedLoc = bed.getLocation();
        Location playerLoc = p.getLocation();

        this.bedMaterial = bed.getType();
        this.bedCoords = locationToString(bedLoc);
        this.bedSpawnCoords = locationToString(playerLoc);
        this.bedWorld = bed.getWorld().getName();

        this.blockX = bed.getX();
        this.blockY = bed.getY();
        this.blockZ = bed.getZ();
        this.blockCoordsParsed = true;

        this.spawnX = playerLoc.getX();
        this.spawnY = playerLoc.getY();
        this.spawnZ = playerLoc.getZ();
        this.spawnCoordsParsed = true;
    }

    private void ensureBlockCoordsParsed() {
        if (!blockCoordsParsed) {
            String[] coords = PlayerUtils.splitThree(bedCoords);
            this.blockX = (int) Double.parseDouble(coords[0]);
            this.blockY = (int) Double.parseDouble(coords[1]);
            this.blockZ = (int) Double.parseDouble(coords[2]);
            this.blockCoordsParsed = true;
        }
    }

    private void ensureSpawnCoordsParsed() {
        if (!spawnCoordsParsed) {
            String[] coords = PlayerUtils.splitThree(bedSpawnCoords);
            this.spawnX = Double.parseDouble(coords[0]);
            this.spawnY = Double.parseDouble(coords[1]);
            this.spawnZ = Double.parseDouble(coords[2]);
            this.spawnCoordsParsed = true;
        }
    }

    public int getBlockX() {
        ensureBlockCoordsParsed();
        return blockX;
    }

    public int getBlockY() {
        ensureBlockCoordsParsed();
        return blockY;
    }

    public int getBlockZ() {
        ensureBlockCoordsParsed();
        return blockZ;
    }

    public double getSpawnX() {
        ensureSpawnCoordsParsed();
        return spawnX;
    }

    public double getSpawnY() {
        ensureSpawnCoordsParsed();
        return spawnY;
    }

    public double getSpawnZ() {
        ensureSpawnCoordsParsed();
        return spawnZ;
    }

    public String getBedName() {
        return bedName;
    }

    public void setBedName(String bedName) {
        this.bedName = bedName;
    }

    private String locationToString(Location loc) {
        return loc.getX() + ":" + loc.getY() + ":" + loc.getZ();
    }

    public Material getBedMaterial() {
        return bedMaterial;
    }

    public String getBedCoords() {
        return bedCoords;
    }

    public String getBedSpawnCoords() {
        return bedSpawnCoords;
    }

    public String getBedWorld() {
        return bedWorld;
    }

    public void setBedWorld(String bedWorld) {
        this.bedWorld = bedWorld;
    }

    public long getBedCooldown() {
        return bedCooldown;
    }

    public void setBedCooldown(long cooldown) {
        this.bedCooldown = cooldown;
    }
}