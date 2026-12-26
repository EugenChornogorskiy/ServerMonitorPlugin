package server.monitor;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.luckperms.api.LuckPermsProvider;
import org.bukkit.Bukkit;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import server.monitor.service.CommandManager;
import server.monitor.listener.EventListener;
import server.monitor.logging.Logger;
import server.monitor.service.PlayerManager;
import server.monitor.service.KeycloakTokenProvider;
import server.monitor.service.TaskManager;
import server.monitor.sender.Sender;

public class ServerMonitor extends JavaPlugin implements Listener {
    @Override
    public void onEnable() {
        saveDefaultConfig();
        PlayerManager playerManager = new PlayerManager();

        Logger logger = new Logger(getConfig().getString("log-file"),this);

        TaskManager taskManager = new TaskManager(logger);

        KeycloakTokenProvider keycloakTokenProvider = new KeycloakTokenProvider(getConfig().getString("keycloak-realm"),
                getConfig().getString("keycloak-clientId"),getConfig().getString("keycloak-secret"),logger);

        Sender sender = new Sender(getConfig().getString("url"), taskManager, this,logger,keycloakTokenProvider);

        CommandManager commandManager = new CommandManager(sender,this,logger,playerManager, LuckPermsProvider.get());

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> commandManager.registerCommands(event.registrar()));

        getServer().getPluginManager().registerEvents(new EventListener(playerManager,taskManager,commandManager), this);

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            sender.send("/player/set", playerManager.getPlayers());
        }, 200L, 200L);
    }
}
