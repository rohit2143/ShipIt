package com.shipit.backend.routing.controller;

import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.entity.AppRoute;
import com.shipit.backend.routing.service.ReverseProxyService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Enumeration;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Local path-based HTTP reverse-proxy gateway (/apps/{appIdentifier}/**)
 * so deployed containers are accessible directly through ShipIt without manual hosts/Nginx setup.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class LocalGatewayProxyController {

    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
            "connection",
            "keep-alive",
            "proxy-authenticate",
            "proxy-authorization",
            "te",
            "trailers",
            "transfer-encoding",
            "upgrade",
            "host",
            "content-length"
    );

    private final ReverseProxyService reverseProxyService;
    private final RoutingProperties routingProperties;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @RequestMapping({"/apps/{appIdentifier}", "/apps/{appIdentifier}/**"})
    public ResponseEntity<byte[]> proxyRequest(
            @PathVariable String appIdentifier,
            HttpServletRequest request,
            @RequestBody(required = false) byte[] body
    ) {
        Optional<AppRoute> routeOpt = reverseProxyService.resolveByIdentifier(appIdentifier);
        if (routeOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(("{\"error\":\"ROUTE_NOT_FOUND\",\"appIdentifier\":\"" + appIdentifier + "\"}").getBytes());
        }

        AppRoute route = routeOpt.get();
        if (!route.isActive() || route.getTargetPort() == null || route.getTargetPort() <= 0) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(("{\"error\":\"APPLICATION_OFFLINE\",\"appIdentifier\":\"" + route.getAppIdentifier() + "\"}").getBytes());
        }

        String prefix = "/apps/" + appIdentifier;
        String requestUri = request.getRequestURI();
        String forwardPath = requestUri.startsWith(prefix) ? requestUri.substring(prefix.length()) : "/";
        if (forwardPath.isEmpty()) {
            forwardPath = "/";
        }
        String query = request.getQueryString();
        String host = routingProperties.getUpstreamHost() != null ? routingProperties.getUpstreamHost() : "127.0.0.1";
        String targetUrl = "http://" + host + ":" + route.getTargetPort() + forwardPath
                + (query != null && !query.isBlank() ? "?" + query : "");

        try {
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .timeout(Duration.ofSeconds(30));

            Enumeration<String> headerNames = request.getHeaderNames();
            if (headerNames != null) {
                while (headerNames.hasMoreElements()) {
                    String name = headerNames.nextElement();
                    if (!HOP_BY_HOP_HEADERS.contains(name.toLowerCase())) {
                        Enumeration<String> values = request.getHeaders(name);
                        while (values.hasMoreElements()) {
                            reqBuilder.header(name, values.nextElement());
                        }
                    }
                }
            }

            reqBuilder.header("X-Forwarded-Prefix", prefix);
            if (request.getHeader("Host") != null) {
                reqBuilder.header("X-Forwarded-Host", request.getHeader("Host"));
            }
            reqBuilder.header("X-Forwarded-Proto", request.getScheme());

            HttpRequest.BodyPublisher publisher = (body != null && body.length > 0)
                    ? HttpRequest.BodyPublishers.ofByteArray(body)
                    : HttpRequest.BodyPublishers.noBody();
            reqBuilder.method(request.getMethod(), publisher);

            HttpResponse<byte[]> upstreamResp = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofByteArray());

            HttpHeaders responseHeaders = new HttpHeaders();
            for (Map.Entry<String, java.util.List<String>> entry : upstreamResp.headers().map().entrySet()) {
                String headerName = entry.getKey();
                if (headerName != null && !HOP_BY_HOP_HEADERS.contains(headerName.toLowerCase())) {
                    responseHeaders.put(headerName, entry.getValue());
                }
            }
            responseHeaders.set("X-ShipIt-App", route.getAppIdentifier());
            responseHeaders.set("X-ShipIt-Subdomain", route.getSubdomain());

            return new ResponseEntity<>(upstreamResp.body(), responseHeaders, HttpStatus.valueOf(upstreamResp.statusCode()));
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Proxy gateway error forwarding to {}: {}", targetUrl, ex.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(("{\"error\":\"UPSTREAM_UNREACHABLE\",\"message\":\""
                            + (ex.getMessage() != null ? ex.getMessage().replace("\"", "'") : "Upstream connection failed")
                            + "\"}").getBytes());
        }
    }
}
