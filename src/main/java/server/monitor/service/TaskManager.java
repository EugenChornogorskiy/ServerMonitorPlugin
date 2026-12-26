package server.monitor.service;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import server.monitor.logging.Logger;
import server.monitor.model.Task;
import server.monitor.model.TaskException;
import server.monitor.sender.Sender;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

public class TaskManager {
    private final Logger logger;
    public TaskManager(Logger logger) {
        this.logger = logger;
    }

    public void handleCommand(Sender sender, Map<UUID, Task> tasks) {
        for (Map.Entry<UUID,Task> task : tasks.entrySet()) {
            Task value = task.getValue();
                try {
                    switch (task.getValue().type()) {
                        case KICK -> kick(value.player_id());
                        case BAN  -> ban(value.player_id(),value.arguments().get("banReason"), Long.parseLong(value.arguments().get("banDuration")));
                        case GIVE -> give(value.player_id(), value.arguments().get("itemName"), Integer.parseInt(value.arguments().get("itemAmount")));
                    }
                    sender.sendCommandStatus(value.id(),true,null);
                } catch (TaskException e) {
                    logger.log("ERROR","service.taskmanager",e.getMessage());
                    sender.sendCommandStatus(value.id(),false, e.getMessage());
                } catch (RuntimeException e) {
                    logger.log("ERROR", "service.taskmanager", "Bad task " + value.id() + ": " + e);
                    sender.sendCommandStatus(value.id(), false, "Invalid task arguments");
                }
        }
    }

    private void kick(UUID id) throws TaskException {
        org.bukkit.entity.Player player = Bukkit.getPlayer(id);
        if (player == null) {
            throw new TaskException(TaskException.Reason.OFFLINE,"Player is offline: " + id);
        }
        player.kick();
    }

    private void ban(UUID id,String reason, Long duration) throws TaskException {
        OfflinePlayer player = Bukkit.getOfflinePlayer(id);
        if (!player.hasPlayedBefore()) {
            throw new TaskException(TaskException.Reason.DONT_PLAYED,"Player don't played before: " + id);
        }
        player.ban(reason, Duration.ofHours(duration),"Admin");
    }

    private void give(UUID id,String name, int amount) throws TaskException {
        org.bukkit.entity.Player player = Bukkit.getPlayer(id);
        if (player == null) {
            throw new TaskException(TaskException.Reason.OFFLINE,"Player is offline: " + id);
        }

        Inventory inv = player.getInventory();
        Inventory test = Bukkit.createInventory(null, 36);
        ItemStack itemStack = getItem(name,amount);
        test.setContents(cloneAll(inv.getStorageContents()));
        Map<Integer, ItemStack> leftover = test.addItem(itemStack.clone());
        if (!leftover.isEmpty()) {
            throw new TaskException(TaskException.Reason.INVENTORY_FULL, "Player " + player.getName() + " is full");
        }

        player.getInventory().addItem(itemStack);
    }

    public ItemStack getItem(String name, int amount) throws TaskException {
        Material material = Material.getMaterial(name);
        if (material == null){
          throw new TaskException(TaskException.Reason.INVALID_ITEM,"Unknown item material " + name) ;
        }
        return new ItemStack(material,amount);
    }

    private ItemStack[] cloneAll(ItemStack[] arr) {
        ItemStack[] copy = new ItemStack[arr.length];
        for (int i = 0; i < arr.length; i++) {
            copy[i] = arr[i] == null ? null : arr[i].clone();
        }
        return copy;
    }
}
