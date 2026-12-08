package com.shipit.backend.routing.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration properties for reverse proxy routing, subdomain generation,
 * local path gateway URLs, and Nginx configuration generation.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "shipit.routing")
public class RoutingProperties {

    /**
     * Base domain suffix for generated application subdomains (e.g. shipit.local or apps.example.com).
     */
    private String baseDomain = "shipit.local";

    /**
     * URL scheme for public subdomain links (http for local dev, https for hosted VPS with TLS).
     */
    private String scheme = "http";

    /**
     * Base URL of the ShipIt HTTP gateway used for local path-based proxy routing (/apps/{slug}/).
     */
    private String gatewayBaseUrl = "http://localhost:8080";

    /**
     * Hostname/IP used by Nginx or the local proxy when forwarding to mapped container ports.
     */
    private String upstreamHost = "127.0.0.1";

    /**
     * Directory where per-application Nginx server block config files are written.
     */
    private String nginxConfigDir = "/tmp/shipit-nginx";

    /**
     * Whether to invoke nginxReloadCommand automatically after writing a config file.
     */
    private boolean nginxReloadEnabled = false;

    /**
     * Shell command used to reload Nginx when nginxReloadEnabled is true.
     */
    private String nginxReloadCommand = "nginx -s reload";
}
