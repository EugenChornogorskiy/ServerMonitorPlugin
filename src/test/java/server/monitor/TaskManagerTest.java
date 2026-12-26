package server.monitor;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;
import server.monitor.logging.Logger;
import server.monitor.sender.Sender;
import server.monitor.model.Task;
import server.monitor.service.TaskManager;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class TaskManagerTest {
    private TaskManager taskManager;
    private final Sender sender = mock(Sender.class);
    private final UUID playerId = UUID.randomUUID();
    private final UUID taskId = UUID.randomUUID();
    private final Logger logger = mock(Logger.class);
    private ServerMock server;
    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        taskManager = new TaskManager(logger);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void kickOnlinePlayerReportsSuccess() {
        Player player = mock(Player.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(player);

            taskManager.handleCommand(sender,
                    Map.of(taskId,new Task(Task.Type.KICK, taskId, playerId, Map.of())));

            verify(player).kick();
            verify(sender).sendCommandStatus(taskId, true,null);
        }
    }

    @Test
    void banOnlinePlayerReportsSuccess() {
        Player player = mock(Player.class);
        when(player.hasPlayedBefore()).thenReturn(true);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getOfflinePlayer(playerId)).thenReturn(player);

            taskManager.handleCommand(sender,
                    Map.of(taskId,new Task(Task.Type.BAN, taskId, playerId, Map.of("banReason", "You have banned", "banDuration", "2"))));

            verify(player).ban("You have banned", Duration.ofHours(2),"Admin");
            verify(sender).sendCommandStatus(taskId, true,null);
        }
    }
    @Test
    void kickOfflinePlayerReportsFailure() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(playerId)).thenReturn(null);

            taskManager.handleCommand(sender,
                    Map.of(taskId,new Task(Task.Type.KICK, taskId, playerId, Map.of())));

            verify(sender).sendCommandStatus(eq(taskId), eq(false),anyString());
        }
    }
    @Test
    void banOfflinePlayerReportsFailure() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            OfflinePlayer offlinePlayer = mock(OfflinePlayer.class);
            when(offlinePlayer.hasPlayedBefore()).thenReturn(false);
            bukkit.when(() -> Bukkit.getOfflinePlayer(playerId)).thenReturn(offlinePlayer);

            taskManager.handleCommand(sender,
                    Map.of(taskId, new Task(Task.Type.BAN, taskId, playerId, Map.of("banReason", "You have banned", "banDuration", "2"))));

            verify(sender).sendCommandStatus(eq(taskId), eq(false),anyString());
        }
    }

    @Test
    void giveOnlinePlayer() {
        PlayerMock player = server.addPlayer();
        Task task = new Task(Task.Type.GIVE, taskId, player.getUniqueId(),
                Map.of("itemName", "DIAMOND_SWORD", "itemAmount", "1"));

        taskManager.handleCommand(sender, Map.of(taskId, task));

        assertTrue(player.getInventory().contains(Material.DIAMOND_SWORD, 1));
        verify(sender).sendCommandStatus(taskId, true,null);
    }

    @Test
    void giveOfflinePlayerReports() {
        UUID offlineId = UUID.randomUUID();
        Task task = new Task(Task.Type.GIVE, taskId, offlineId,
                Map.of("itemName", "DIAMOND_SWORD", "itemAmount", "1"));

        taskManager.handleCommand(sender, Map.of(taskId, task));

        verify(sender).sendCommandStatus(eq(taskId), eq(false),anyString());
    }
}
