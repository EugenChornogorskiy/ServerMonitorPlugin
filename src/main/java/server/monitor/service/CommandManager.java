package server.monitor.service;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import server.monitor.logging.Logger;
import server.monitor.model.Privilege;
import server.monitor.model.PurchaseException;
import server.monitor.sender.Sender;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;


public class CommandManager {
    private final Sender sender;
    private final JavaPlugin plugin;
    private final Logger logger;
    private final PlayerManager playerManager;
    private final LuckPerms lp;
    public CommandManager(Sender sender, JavaPlugin plugin,Logger logger,PlayerManager playerManager,LuckPerms lp) {
        this.sender = sender;
        this.plugin = plugin;
        this.logger = logger;
        this.playerManager = playerManager;
        this.lp = lp;
    }
    public void registerCommands(Commands commands) {
        commands.register(playerCommand("authorize", "code", this::authorize),
                "Link your account using a code from the website");
        commands.register(playerCommand("get", "code", this::getPurchase),
                "Receive a purchase using its code");
    }

    private LiteralCommandNode<CommandSourceStack> playerCommand(String name, String argument, BiConsumer<Player, String> action) {
        return Commands.literal(name)
                .then(Commands.argument(argument, StringArgumentType.word())
                        .executes(ctx -> {
                            if (!(ctx.getSource().getExecutor() instanceof Player player)) {
                                ctx.getSource().getSender().sendMessage(Component.text("Only players can use this command", NamedTextColor.RED));
                                return 0;
                            }
                            action.accept(player, StringArgumentType.getString(ctx, argument));
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();
    }
    public void authorize(Player player, String code) {
        sender.authorizeAccount(player.getUniqueId(), code, player.getName()).thenAccept(response ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    switch (response.status()){
                        case OK -> player.sendMessage(Component.text("Account authorized", NamedTextColor.GREEN));
                        case NOT_FOUND -> player.sendMessage(Component.text("Player not found", NamedTextColor.RED));
                        case CONFLICT -> player.sendMessage(Component.text("Player already authorized", NamedTextColor.RED));
                        case UNAVAILABLE -> player.sendMessage(Component.text("Server unavailable", NamedTextColor.RED));
                        case SERVER_ERROR -> player.sendMessage(Component.text("Server error", NamedTextColor.RED));
                    }
                })
        );
    }
    public void getPurchase(Player player, String purchase) {
        sender.getPurchase(player.getUniqueId(), purchase).thenAccept(response ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    ItemStack[] initialInventory = cloneAll(player.getInventory().getStorageContents());;
                    switch (response.status()){
                        case OK -> {
                            Long id = response.data().id();
                            List<Sender.PurchaseItem> purchaseItems = response.data().items();
                            try{
                                givePurchaseItems(player,purchaseItems);
                                givePurchaseRoles(player,response.data().id(),response.data().privileges());
                                player.sendMessage(Component.text("Thank you for buying", NamedTextColor.GREEN));
                                sender.closePurchase(id, Sender.ClosePurchase.Status.SUCCESS);
                            } catch (PurchaseException e){
                                switch (e.reason()){
                                    case INVALID_ITEM -> {
                                        logger.log("ERROR", "CommandManager.getPuchase",e.getMessage());
                                        player.sendMessage(Component.text("Error with: " + purchase + " contact admin", NamedTextColor.RED));
                                    }
                                    case OFFLINE -> {
                                        logger.log("ERROR", "CommandManager.getPuchase",e.getMessage());
                                    }
                                    case INVENTORY_FULL -> {
                                        player.sendMessage(Component.text("Your inventory is full: please clear some space", NamedTextColor.RED));
                                    }
                                    case INVALID_GROUP -> {
                                        player.sendMessage(Component.text("Error with: " + purchase + " contact admin", NamedTextColor.RED));
                                        logger.log("ERROR", "CommandManager.getPuchase",e.getMessage());
                                    }
                                }
                                player.getInventory().setStorageContents(initialInventory);
                                sender.closePurchase(id, Sender.ClosePurchase.Status.FAILURE);
                            }
                        }
                        case NOT_FOUND -> {
                            player.sendMessage(Component.text("You don't have " + purchase + " in your purchases", NamedTextColor.RED));
                        }
                        case CONFLICT -> {
                            player.sendMessage(Component.text(purchase + " is already in progress", NamedTextColor.RED));
                        }
                        case UNAVAILABLE -> {
                            player.sendMessage(Component.text("Server unavailable", NamedTextColor.RED));
                        }
                        default -> {
                            player.sendMessage(Component.text("Server error", NamedTextColor.RED));
                        }
                    }
                })
        );
    }
    private void givePurchaseItems(Player player, List<Sender.PurchaseItem> purchaseItems) throws PurchaseException{
        if (!player.isOnline()){
            throw new PurchaseException(PurchaseException.Reason.OFFLINE, "Player " + player.getName() + " is offline");
        }
        List<ItemStack> items = new ArrayList<>();
        PlayerInventory inv = player.getInventory();
            for (Sender.PurchaseItem item : purchaseItems) {
                try {
                    ItemStack itemStack = new ItemStack(Material.valueOf(item.material()), item.amount());
                    items.add(itemStack);
                } catch (IllegalArgumentException e) {
                    throw new PurchaseException(PurchaseException.Reason.INVALID_ITEM, "Unknown item material " + item.material());
                }
            }
            Inventory test = Bukkit.createInventory(null, 36);
            test.setContents(cloneAll(inv.getStorageContents()));
            Map<Integer, ItemStack> leftover = test.addItem(cloneAll(items.toArray(new ItemStack[0])));
            if (!leftover.isEmpty()) {
                throw new PurchaseException(PurchaseException.Reason.INVENTORY_FULL, "Player " + player.getName() + " is full");
            }
            for(ItemStack itemStack : items) {
                player.getInventory().addItem(itemStack);
                logger.log("INFO", "CommandManager.getPuchase", "Give " + itemStack.getType() + " to " + player.getName());
            }
            playerManager.updateInventory(player.getUniqueId(), player.getInventory());
    }
    private ItemStack[] cloneAll(ItemStack[] arr) {
        ItemStack[] copy = new ItemStack[arr.length];
        for (int i = 0; i < arr.length; i++) {
            copy[i] = arr[i] == null ? null : arr[i].clone();
        }
        return copy;
    }
    private void givePurchaseRoles(Player player,Long id,List<Privilege> privileges) throws PurchaseException{
        if (!player.isOnline()){
            throw new PurchaseException(PurchaseException.Reason.OFFLINE, "Player " + player.getName() + " is offline");
        }
        for (Privilege p : privileges) {
            if (lp.getGroupManager().getGroup(p.type()) == null)
                throw new PurchaseException(PurchaseException.Reason.INVALID_GROUP, "Unknown group " + p.type());
        }
        lp.getUserManager().modifyUser(player.getUniqueId(), user -> {
            for (Privilege p : privileges) {
                var b = InheritanceNode.builder(p.type());
                if (p.duration() != null) {
                    b.expiry(p.duration());
                }
                user.data().add(b.build());
            }
        }).whenComplete((v, ex) -> {
            if (ex != null) {
                logger.log("ERROR", "CommandManager.getPurchase",
                        "Items given but roles FAILED, purchase " + id + ": " + ex);
            }
        });
    }
}
