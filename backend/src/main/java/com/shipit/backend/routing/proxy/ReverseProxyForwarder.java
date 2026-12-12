package com.shipit.backend.routing.proxy;

import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.entity.AppRoute;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Shared HTTP proxy forwarding engine used by both the path-based gateway
 * (/apps/{appIdentifier}/**) and host-header subdomain filter (*.localhost / *.shipit.local).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReverseProxyForwarder {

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

    private static final Pattern ROOT_RELATIVE_ATTR_PATTERN =
            Pattern.compile("(?i)\\b(src|href|action)=(['\"])/(?!/)([^'\"]*)\\2");

    private final RoutingProperties routingProperties;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public ResponseEntity<byte[]> forward(
            AppRoute route,
            String forwardPath,
            String pathPrefix,
            HttpServletRequest request,
            byte[] body
    ) {
        if (route == null || !route.isActive() || route.getTargetPort() == null || route.getTargetPort() <= 0) {
            String appId = route != null ? route.getAppIdentifier() : "unknown";
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(("{\"error\":\"APPLICATION_OFFLINE\",\"appIdentifier\":\"" + appId + "\"}").getBytes(StandardCharsets.UTF_8));
        }

        String normalizedPath = (forwardPath == null || forwardPath.isEmpty()) ? "/" : forwardPath;
        String query = request.getQueryString();
        String host = routingProperties.getUpstreamHost() != null ? routingProperties.getUpstreamHost() : "127.0.0.1";
        String targetUrl = "http://" + host + ":" + route.getTargetPort() + normalizedPath
                + (query != null && !query.isBlank() ? "?" + query : "");

        try {
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .timeout(Duration.ofSeconds(30));

            Enumeration<String> headerNames = request.getHeaderNames();
            if (headerNames != null) {
                while (headerNames.hasMoreElements()) {
                    String name = headerNames.nextElement();
                    if (!HOP_BY_HOP_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                        Enumeration<String> values = request.getHeaders(name);
                        while (values.hasMoreElements()) {
                            reqBuilder.header(name, values.nextElement());
                        }
                    }
                }
            }

            if (pathPrefix != null && !pathPrefix.isBlank()) {
                reqBuilder.header("X-Forwarded-Prefix", pathPrefix);
            }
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
            for (Map.Entry<String, List<String>> entry : upstreamResp.headers().map().entrySet()) {
                String headerName = entry.getKey();
                if (headerName != null && !HOP_BY_HOP_HEADERS.contains(headerName.toLowerCase(Locale.ROOT))) {
                    responseHeaders.put(headerName, entry.getValue());
                }
            }
            responseHeaders.set("X-ShipIt-App", route.getAppIdentifier());
            responseHeaders.set("X-ShipIt-Subdomain", route.getSubdomain());

            byte[] responseBody = upstreamResp.body();
            MediaType contentType = responseHeaders.getContentType();
            if (pathPrefix != null && !pathPrefix.isBlank()
                    && responseBody != null
                    && contentType != null
                    && MediaType.TEXT_HTML.isCompatibleWith(contentType)) {
                String html = new String(responseBody, StandardCharsets.UTF_8);
                String rewritten = rewriteRootRelativeHtmlPaths(html, pathPrefix);
                responseBody = rewritten.getBytes(StandardCharsets.UTF_8);
            }

            return new ResponseEntity<>(responseBody, responseHeaders, HttpStatus.valueOf(upstreamResp.statusCode()));
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Proxy gateway error forwarding to {}: {}", targetUrl, ex.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(("{\"error\":\"UPSTREAM_UNREACHABLE\",\"message\":\""
                            + (ex.getMessage() != null ? ex.getMessage().replace("\"", "'") : "Upstream connection failed")
                            + "\"}").getBytes(StandardCharsets.UTF_8));
        }
    }

    String rewriteRootRelativeHtmlPaths(String html, String pathPrefix) {
        String cleanPrefix = pathPrefix.endsWith("/") ? pathPrefix.substring(0, pathPrefix.length() - 1) : pathPrefix;
        String replacement = "$1=$2" + cleanPrefix + "/$3$2";
        return ROOT_RELATIVE_ATTR_PATTERN.matcher(html).replaceAll(replacement);
    }
}
