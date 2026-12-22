package me.gabij.multiplebedspawn.commands;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import me.gabij.multiplebedspawn.MultipleBedSpawn;
import me.gabij.multiplebedspawn.models.PlayerBedsData;
import me.gabij.multiplebedspawn.utils.BedDataCache;
import me.gabij.multiplebedspawn.utils.BedsUtils;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ShareCommand implements BasicCommand {
    private final MultipleBedSpawn plugin;

    public ShareCommand(MultipleBedSpawn plugin) {
        this.plugin = plugin;
    }

    public ShareCommand(MultipleBedSpawn plugin, String name) {
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSourceStack stack, String[] args) {
        CommandSender sender = stack.getSender();
        if (args.length != 1) {
            sender.sendMessage(Component.text("Usage: /sharebed <player>", NamedTextColor.RED));
            return;
        }

        if (sender instanceof Player ownerPlayer) {
            Player receiverPlayer = Bukkit.getPlayer(args[0]);
            if (receiverPlayer == null) {
                ownerPlayer.sendMessage(Component.text(plugin.getMessages("player-not-found"), NamedTextColor.RED));
                return;
            }
            if (receiverPlayer == ownerPlayer) {
                return;
            }
            Block bed = BedsUtils.checkIfIsBed(ownerPlayer.getTargetBlockExact(4));
            if (bed != null) {
                PlayerBedsData playerBedsData = BedDataCache.get(ownerPlayer);
                String bedUUID = BedsUtils.findBedUUIDAt(playerBedsData, bed);

                if (bedUUID == null) {
                    ownerPlayer.sendMessage(Component.text(plugin.getMessages("bed-not-registered-message"), NamedTextColor.RED));
                    return;
                }

                PlayerBedsData receiverBedsData = BedDataCache.get(receiverPlayer);
                if (BedsUtils.findBedUUIDAt(receiverBedsData, bed) != null) {
                    ownerPlayer.sendMessage(Component.text("That player already has this bed registered!", NamedTextColor.RED));
                    return;
                }

                playerBedsData.shareBed(receiverBedsData, bedUUID);
                BedDataCache.set(receiverPlayer, receiverBedsData);
                BedDataCache.set(ownerPlayer, playerBedsData);

                if (plugin.getConfig().getBoolean("exclusive-bed")) {
                    BedsUtils.setExclusiveBedOwner(bed, receiverPlayer.getUniqueId().toString());
                }

                receiverPlayer.sendMessage(MultipleBedSpawn.LEGACY_SERIALIZER.deserialize(
                        plugin.getMessages("bed-registered-successfully-message")));
            } else {
                ownerPlayer.sendMessage(Component.text(plugin.getMessages("bed-not-found-message"), NamedTextColor.RED));
            }
        }
    }
}