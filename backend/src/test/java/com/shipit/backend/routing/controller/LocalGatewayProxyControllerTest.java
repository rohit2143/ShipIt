package com.shipit.backend.routing.controller;

import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.entity.AppRoute;
import com.shipit.backend.routing.proxy.ReverseProxyForwarder;
import com.shipit.backend.routing.service.ReverseProxyService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class LocalGatewayProxyControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ReverseProxyService reverseProxyService;

    private RoutingProperties routingProperties;

    @BeforeEach
    void setUp() {
        routingProperties = new RoutingProperties();
        routingProperties.setUpstreamHost("127.0.0.1");
        ReverseProxyForwarder forwarder = new ReverseProxyForwarder(routingProperties);
        LocalGatewayProxyController controller = new LocalGatewayProxyController(reverseProxyService, forwarder);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    @DisplayName("Returns 404 when app identifier is unknown")
    void shouldReturn404ForUnknownApp() throws Exception {
        when(reverseProxyService.resolveByIdentifier("missing")).thenReturn(Optional.empty());

        mockMvc.perform(get("/apps/missing/"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("ROUTE_NOT_FOUND")));
    }

    @Test
    @DisplayName("Returns 503 when app route is inactive")
    void shouldReturn503WhenOffline() throws Exception {
        AppRoute offline = AppRoute.builder()
                .appIdentifier("syncpad")
                .subdomain("syncpad.shipit.local")
                .active(false)
                .targetPort(10002)
                .build();
        when(reverseProxyService.resolveByIdentifier("syncpad")).thenReturn(Optional.of(offline));

        mockMvc.perform(get("/apps/syncpad"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("APPLICATION_OFFLINE")));
    }

    @Test
    @DisplayName("Forwards live HTTP requests to upstream container port and strips /apps/{id} prefix")
    void shouldProxyHttpRequestToUpstreamPort() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/ping", exchange -> {
                String payload = "pong:" + exchange.getRequestURI().getQuery();
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/plain");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();

            int port = server.getAddress().getPort();
            AppRoute live = AppRoute.builder()
                    .appIdentifier("chat-app")
                    .subdomain("chat-app.shipit.local")
                    .targetPort(port)
                    .active(true)
                    .build();
            when(reverseProxyService.resolveByIdentifier("chat-app")).thenReturn(Optional.of(live));

            mockMvc.perform(get("/apps/chat-app/ping").queryParam("ok", "1"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-ShipIt-App", "chat-app"))
                    .andExpect(content().string("pong:ok=1"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Rewrites root-relative HTML asset URLs under /apps/{id}/ for Vite/React SPAs")
    void shouldRewriteRootRelativeHtmlAssets() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/", exchange -> {
                String html = "<html><head><link rel=\"icon\" href=\"/vite.svg\"><script type=\"module\" src=\"/assets/index.js\"></script></head><body></body></html>";
                byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/html");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();

            int port = server.getAddress().getPort();
            AppRoute live = AppRoute.builder()
                    .appIdentifier("chat-app")
                    .subdomain("chat-app.shipit.local")
                    .targetPort(port)
                    .active(true)
                    .build();
            when(reverseProxyService.resolveByIdentifier("chat-app")).thenReturn(Optional.of(live));

            mockMvc.perform(get("/apps/chat-app/"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"/apps/chat-app/vite.svg\"")))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("src=\"/apps/chat-app/assets/index.js\"")));
        } finally {
            server.stop(0);
        }
    }
}
