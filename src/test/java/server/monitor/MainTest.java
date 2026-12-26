package server.monitor;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

public class MainTest {
    private ServerMock server;
    private ServerMonitor plugin;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        try (MockedStatic<LuckPermsProvider> lp = mockStatic(LuckPermsProvider.class)) {
            lp.when(LuckPermsProvider::get).thenReturn(mock(LuckPerms.class));
            plugin = MockBukkit.load(ServerMonitor.class);
        }
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void mainEnableTest() {
        assertTrue(plugin.isEnabled());
    }
}