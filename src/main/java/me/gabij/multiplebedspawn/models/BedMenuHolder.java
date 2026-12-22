package me.gabij.multiplebedspawn.models;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class BedMenuHolder implements InventoryHolder {

    public enum MenuType {
        RESPAWN,
        MANAGE,
        REMOVE
    }

    private final MenuType type;
    private final boolean deathRespawn;
    private Inventory inventory;

    public BedMenuHolder(MenuType type, boolean deathRespawn) {
        this.type = type;
        this.deathRespawn = deathRespawn;
    }

    public MenuType getType() {
        return type;
    }

    public boolean isDeathRespawn() {
        return deathRespawn;
    }

    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}