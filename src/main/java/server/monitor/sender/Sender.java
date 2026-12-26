package server.monitor.sender;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import server.monitor.logging.Logger;
import server.monitor.model.Player;
import server.monitor.model.Privilege;
import server.monitor.model.Task;
import server.monitor.service.KeycloakTokenProvider;
import server.monitor.service.TaskManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

public class Sender {
    private final TaskManager taskManager;
    private final HttpClient client;
    private final String url;
    private final JavaPlugin plugin;
    private final Logger logger;
    private  final KeycloakTokenProvider keycloakTokenProvider;

    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(LocalDateTime.class,
                    (JsonSerializer<LocalDateTime>) (src, type, ctx) -> new JsonPrimitive(src.toString()))
            .create();

    public Sender (String url, TaskManager taskManager, JavaPlugin plugin, Logger logger,KeycloakTokenProvider keycloakTokenProvider) {
        this.client =  HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.taskManager = taskManager;
        this.url = url;
        this.plugin = plugin;
        this.logger = logger;
        this.keycloakTokenProvider = keycloakTokenProvider;
    }

    public void send(String path, Map<UUID, Player> data) {
        handleSend(Method.POST,path, new Players(data), (response) ->  {
            Map<UUID, Task> tasks = GSON.fromJson(response.body(), TasksResponseDto.class).data().tasks();
            Bukkit.getScheduler().runTask(plugin, () -> taskManager.handleCommand(this, tasks));
            return true;
        }, null);
    }

    public void sendCommandStatus(UUID id, boolean status, String reason) {
        handleSend(Method.PATCH,"/task/status", new TaskStatus(id,status,reason), response -> true, null);
    }

    public CompletableFuture<Response<Boolean>> authorizeAccount(UUID id, String code,String nickname) {
        return handleSend(Method.PATCH,"/player/authorize", new AuthorizationMessage(id,code,nickname), response -> true, false);
    }

    public CompletableFuture<Response<Purchase>> getPurchase(UUID id, String code) {
        return handleSend(Method.GET,"/purchase/get?id=" + id + "&code=" + code, null, response -> GSON.fromJson(response.body(), PurchaseResponseDto.class).data(), null);
    }

    public void closePurchase(Long id, ClosePurchase.Status status) {
        handleSend(Method.PATCH,"/purchase/close", new ClosePurchase(id,status), response -> true, null);
    }

    private <T> CompletableFuture<Response<T>> handleSend(Method method, String path, Object data,
                                                           Function<HttpResponse<String>, T> onSuccess, T fallback) {
        HttpRequest.BodyPublisher body = (data == null)
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(GSON.toJson(data));

        return keycloakTokenProvider.getToken()
                .thenCompose(token -> client.sendAsync(
                        HttpRequest.newBuilder(URI.create(url + path))
                                .timeout(Duration.ofSeconds(5))
                                .header("Content-Type", "application/json")
                                .header("Authorization", "Bearer " + token)
                                .method(method.name(), body)
                                .build(),
                        HttpResponse.BodyHandlers.ofString()))
                .handle((response, error) -> {
                    if (error != null) {
                        Throwable cause = error.getCause() != null ? error.getCause() : error;
                        logger.log("ERROR", path, cause.getMessage());
                        return new Response<>(Response.Status.UNAVAILABLE, fallback);
                    }

                    int code = response.statusCode();
                    logger.log(code == 200 ? "INFO" : "ERROR", path, "HTTP: " + code);

                    return switch (code) {
                        case 200 -> {
                            try {
                                T responseData = onSuccess.apply(response);
                                if (responseData == null) {
                                    logger.log("ERROR", path, "Empty response body");
                                    yield new Response<>(Response.Status.SERVER_ERROR, fallback);
                                }
                                yield new Response<>(Response.Status.OK, responseData);
                            } catch (Exception e) {
                                logger.log("ERROR", path, "Bad response body: " + e);
                                yield new Response<>(Response.Status.SERVER_ERROR, fallback);
                            }
                        }
                        case 404 -> new Response<>(Response.Status.NOT_FOUND, fallback);
                        case 409 -> new Response<>(Response.Status.CONFLICT, fallback);
                        default  -> new Response<>(Response.Status.SERVER_ERROR, fallback);
                    };
                });
    }
    public record Tasks (Map<UUID,Task> tasks) { }
    public record TaskStatus(UUID id, boolean success, String reason) {}
    public record AuthorizationMessage(UUID id, String code,String nickname) {}
    public record PurchaseItem (String material, int amount) { }
    public record PurchaseResponseDto(Purchase data) {}
    public record Purchase (long id,List<PurchaseItem> items,List<Privilege> privileges) { }
    public record Response<T> (Status status, T data) {
        public enum Status {
            OK,
            NOT_FOUND,
            CONFLICT,
            UNAVAILABLE,
            SERVER_ERROR
        }
    }
    public record ClosePurchase(Long id,Status status) {
        public enum Status {
            SUCCESS,
            FAILURE
        }
    }
    public record TasksResponseDto(Tasks data) {}
    public enum Method { GET, POST, PUT, DELETE, PATCH }
    public record Players (Map<UUID, Player> players) { }

}
