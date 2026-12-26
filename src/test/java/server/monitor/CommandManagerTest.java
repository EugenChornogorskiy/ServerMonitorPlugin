package server.monitor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.luckperms.api.LuckPerms;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import server.monitor.service.CommandManager;
import server.monitor.logging.Logger;
import server.monitor.service.PlayerManager;
import server.monitor.sender.Sender;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.mockito.Mockito.*;

class CommandManagerTest {
    private final JavaPlugin plugin = mock(JavaPlugin.class);
    private final Sender sender = mock(Sender.class);
    private final PlayerManager playerManager = mock(PlayerManager.class);
    private final Logger logger = mock(Logger.class);
    private final LuckPerms luckPerms = mock(LuckPerms.class);
    private final CommandManager commandManager = new CommandManager(sender,plugin,logger,playerManager,luckPerms);
    private final UUID playerId = UUID.randomUUID();
    @Test
    void authorizeCommandHandle() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(playerId);
        when(player.getName()).thenReturn("Riven");
        when(sender.authorizeAccount(playerId, "1111","Riven"))
                .thenReturn(CompletableFuture.completedFuture(new Sender.Response<>(Sender.Response.Status.OK,true)));

        BukkitScheduler scheduler = mock(BukkitScheduler.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);

            commandManager.authorize(player,"1111");

            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTask(eq(plugin), captor.capture());

            captor.getValue().run();

            verify(player).sendMessage(Component.text("Account authorized", NamedTextColor.GREEN));
        }
    }
    @Test
    void authorizeCommandHandleFailure() {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(playerId);
        when(player.getName()).thenReturn("Riven");
        when(sender.authorizeAccount(playerId, "1111","Riven"))
                .thenReturn(CompletableFuture.completedFuture(new Sender.Response<>(Sender.Response.Status.SERVER_ERROR,false)));

        BukkitScheduler scheduler = mock(BukkitScheduler.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);

            commandManager.authorize(player,"1111");

            ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTask(eq(plugin), captor.capture());

            captor.getValue().run();
            verify(player).sendMessage(Component.text("Server error", NamedTextColor.RED));
        }
    }
}
