package com.shipit.backend.routing.proxy;

import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.entity.AppRoute;
import com.shipit.backend.routing.service.ReverseProxyService;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SubdomainReverseProxyFilterTest {

    @Mock
    private ReverseProxyService reverseProxyService;

    @Mock
    private FilterChain filterChain;

    private SubdomainReverseProxyFilter filter;

    @BeforeEach
    void setUp() {
        RoutingProperties props = new RoutingProperties();
        props.setUpstreamHost("127.0.0.1");
        filter = new SubdomainReverseProxyFilter(reverseProxyService, new ReverseProxyForwarder(props));
    }

    @Test
    @DisplayName("Passes primary localhost requests directly to filter chain")
    void shouldPassThroughLocalhost() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/projects");
        request.addHeader("Host", "localhost:8080");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verifyNoInteractions(reverseProxyService);
    }

    @Test
    @DisplayName("Proxies *.localhost subdomain requests to active container root")
    void shouldProxySubdomainRequests() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try {
            server.createContext("/assets/app.js", exchange -> {
                byte[] bytes = "console.log('ok');".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/javascript");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();

            AppRoute route = AppRoute.builder()
                    .appIdentifier("chat-app")
                    .subdomain("chat-app.shipit.local")
                    .targetPort(server.getAddress().getPort())
                    .active(true)
                    .build();
            when(reverseProxyService.resolveByHostHeader("chat-app.localhost:8080"))
                    .thenReturn(Optional.of(route));

            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/assets/app.js");
            request.addHeader("Host", "chat-app.localhost:8080");
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, filterChain);

            verifyNoInteractions(filterChain);
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString()).isEqualTo("console.log('ok');");
        } finally {
            server.stop(0);
        }
    }
}
