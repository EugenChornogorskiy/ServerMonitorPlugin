package server.monitor;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.monitor.logging.Logger;
import server.monitor.service.KeycloakTokenProvider;
import server.monitor.sender.Sender;
import server.monitor.service.TaskManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SenderTest {
    private MockWebServer server;
    private Sender sender;
    private TaskManager taskManager;
    private JavaPlugin plugin;
    private Logger logger;
    private KeycloakTokenProvider keycloakTokenProvider;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        taskManager = mock(TaskManager.class);
        plugin = mock(JavaPlugin.class);
        logger = mock(Logger.class);
        String baseUrl = server.url("/").toString().replaceAll("/$", "");
        keycloakTokenProvider = mock(KeycloakTokenProvider.class);
        sender = new Sender(baseUrl,taskManager,plugin,logger,keycloakTokenProvider);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void sendPostsJsonWithKeycloak() throws Exception {
        when(keycloakTokenProvider.getToken()).thenReturn(CompletableFuture.completedFuture("TOKEN"));
        server.enqueue(new MockResponse().setResponseCode(200).setBody("{\"tasks\":[]}"));

        sender.send("/player/set", Map.of());
        RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(req);
        assertAll(
                () -> assertEquals("POST", req.getMethod()),
                () -> assertEquals("/player/set", req.getPath()),
                () -> assertEquals("Bearer TOKEN", req.getHeader("Authorization")),
                () -> assertEquals("{\"players\":{}}", req.getBody().readUtf8())
        );
    }


    @Test
    void sendDoesNotHandleTasksOnError() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(500).setBody("fail"));

        sender.send("/player/set", Map.of());

        server.takeRequest(5, TimeUnit.SECONDS);
        Thread.sleep(300);
        verifyNoInteractions(taskManager);
    }

    @Test
    void sendCommandStatusPostsIdAndSuccess() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));
        UUID id = UUID.randomUUID();

        sender.sendCommandStatus(id, true, null);

        RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("/task/status", req.getPath());
        String body = req.getBody().readUtf8();
        assertTrue(body.contains(id.toString()));
    }
    @Test
    void authorizeAccount() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(200));
        UUID id = UUID.randomUUID();

        sender.authorizeAccount(id, "1111","Riven");

        RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("/player/authorize", req.getPath());
        String body = req.getBody().readUtf8();
        assertTrue(body.contains(id.toString()));
    }
    @Test
    void authorizeAccountFailureStatus() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(400));
        UUID id = UUID.randomUUID();

        Sender.Response<Boolean> result = sender.authorizeAccount(id, "1111","Riven").get(5, TimeUnit.SECONDS);
        assertEquals(Sender.Response.Status.SERVER_ERROR, result.status());

        RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(req);
        assertEquals("/player/authorize", req.getPath());
        verify(logger).log("ERROR","/player/authorize", "HTTP: 400");
    }
    @Test
    void authorizeAccountFailure() throws Exception {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));
        UUID id = UUID.randomUUID();

        Sender.Response<Boolean> result = sender.authorizeAccount(id, "1111","Riven").get(5, TimeUnit.SECONDS);
        assertEquals(Sender.Response.Status.UNAVAILABLE, result.status());

        RecordedRequest req = server.takeRequest(5, TimeUnit.SECONDS);
        assertNotNull(req);
        verify(logger).log(eq("ERROR"), eq("/player/authorize"), anyString());
    }

}
