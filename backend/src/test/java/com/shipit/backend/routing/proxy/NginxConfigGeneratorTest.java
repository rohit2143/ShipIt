package com.shipit.backend.routing.proxy;

import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.entity.AppRoute;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class NginxConfigGeneratorTest {

    @TempDir
    Path tempDir;

    private RoutingProperties properties;
    private NginxConfigGenerator generator;

    @BeforeEach
    void setUp() {
        properties = new RoutingProperties();
        properties.setBaseDomain("shipit.local");
        properties.setUpstreamHost("127.0.0.1");
        properties.setNginxConfigDir(tempDir.toString());
        properties.setNginxReloadEnabled(false);
        generator = new NginxConfigGenerator(properties);
    }

    @Test
    @DisplayName("Should render active HTTP Nginx proxy configuration")
    void shouldRenderActiveHttpServerBlock() {
        AppRoute route = AppRoute.builder()
                .appIdentifier("syncpad")
                .subdomain("syncpad.shipit.local")
                .targetPort(10002)
                .active(true)
                .httpsEnabled(false)
                .build();

        String conf = generator.renderServerBlock(route);

        assertThat(conf).contains("listen 80;");
        assertThat(conf).contains("server_name syncpad.shipit.local;");
        assertThat(conf).contains("proxy_pass http://127.0.0.1:10002;");
        assertThat(conf).contains("add_header X-ShipIt-App \"syncpad\" always;");
    }

    @Test
    @DisplayName("Should render HTTPS redirect + TLS 443 server block when httpsEnabled is true")
    void shouldRenderHttpsServerBlock() {
        AppRoute route = AppRoute.builder()
                .appIdentifier("chat-app-backend")
                .subdomain("chat-app-backend.shipit.local")
                .targetPort(10001)
                .active(true)
                .httpsEnabled(true)
                .build();

        String conf = generator.renderServerBlock(route);

        assertThat(conf).contains("return 301 https://$host$request_uri;");
        assertThat(conf).contains("listen 443 ssl http2;");
        assertThat(conf).contains("/etc/letsencrypt/live/chat-app-backend.shipit.local/fullchain.pem;");
        assertThat(conf).contains("proxy_pass http://127.0.0.1:10001;");
    }

    @Test
    @DisplayName("Should render 503 offline maintenance block when route is inactive")
    void shouldRender503WhenInactive() {
        AppRoute route = AppRoute.builder()
                .appIdentifier("idle-app")
                .subdomain("idle-app.shipit.local")
                .targetPort(null)
                .active(false)
                .build();

        String conf = generator.renderServerBlock(route);

        assertThat(conf).contains("return 503");
        assertThat(conf).contains("APPLICATION_OFFLINE");
        assertThat(conf).doesNotContain("proxy_pass");
    }

    @Test
    @DisplayName("Should persist Nginx config file inside configured directory")
    void shouldWriteConfigFile() throws Exception {
        AppRoute route = AppRoute.builder()
                .appIdentifier("demo-api")
                .subdomain("demo-api.shipit.local")
                .targetPort(10010)
                .active(true)
                .build();

        String writtenPath = generator.writeConfigFile(route);

        assertThat(writtenPath).isNotNull();
        Path file = Path.of(writtenPath);
        assertThat(Files.exists(file)).isTrue();
        assertThat(Files.readString(file)).contains("server_name demo-api.shipit.local;");
    }
}
