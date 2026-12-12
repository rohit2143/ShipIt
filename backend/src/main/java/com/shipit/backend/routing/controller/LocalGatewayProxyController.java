package com.shipit.backend.routing.controller;

import com.shipit.backend.routing.entity.AppRoute;
import com.shipit.backend.routing.proxy.ReverseProxyForwarder;
import com.shipit.backend.routing.service.ReverseProxyService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Local path-based HTTP reverse-proxy gateway (/apps/{appIdentifier}/**)
 * so deployed containers are accessible directly through ShipIt without manual hosts/Nginx setup.
 */
@RestController
@RequiredArgsConstructor
public class LocalGatewayProxyController {

    private final ReverseProxyService reverseProxyService;
    private final ReverseProxyForwarder reverseProxyForwarder;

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
                    .body(("{\"error\":\"ROUTE_NOT_FOUND\",\"appIdentifier\":\"" + appIdentifier + "\"}").getBytes(StandardCharsets.UTF_8));
        }

        AppRoute route = routeOpt.get();
        String prefix = "/apps/" + appIdentifier;
        String requestUri = request.getRequestURI();

        if (!route.isActive() || route.getTargetPort() == null || route.getTargetPort() <= 0) {
            return reverseProxyForwarder.forward(route, "/", prefix, request, body);
        }

        // Ensure trailing slash on GET /apps/{id} so relative assets resolve under the app base path
        if ("GET".equalsIgnoreCase(request.getMethod()) && requestUri.equals(prefix)) {
            String query = request.getQueryString();
            String redirectLocation = prefix + "/" + (query != null && !query.isBlank() ? "?" + query : "");
            return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT)
                    .header(HttpHeaders.LOCATION, redirectLocation)
                    .build();
        }

        String forwardPath = requestUri.startsWith(prefix) ? requestUri.substring(prefix.length()) : "/";
        if (forwardPath.isEmpty()) {
            forwardPath = "/";
        }

        return reverseProxyForwarder.forward(route, forwardPath, prefix, request, body);
    }
}
