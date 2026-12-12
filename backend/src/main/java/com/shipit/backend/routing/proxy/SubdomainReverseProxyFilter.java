package com.shipit.backend.routing.proxy;

import com.shipit.backend.routing.entity.AppRoute;
import com.shipit.backend.routing.service.ReverseProxyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Intercepts requests addressed to generated application subdomains
 * (e.g. chat-app.localhost:8080 or chat-app.shipit.local) before Spring Security
 * and forwards them to the container at root path '/' so SPAs work natively.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class SubdomainReverseProxyFilter extends OncePerRequestFilter {

    private final ReverseProxyService reverseProxyService;
    private final ReverseProxyForwarder reverseProxyForwarder;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String hostHeader = request.getHeader("Host");
        if (isPrimaryControlPlaneHost(hostHeader)) {
            filterChain.doFilter(request, response);
            return;
        }

        Optional<AppRoute> routeOpt = reverseProxyService.resolveByHostHeader(hostHeader);
        if (routeOpt.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        byte[] body = StreamUtils.copyToByteArray(request.getInputStream());
        ResponseEntity<byte[]> upstream = reverseProxyForwarder.forward(
                routeOpt.get(),
                request.getRequestURI(),
                null,
                request,
                body
        );

        response.setStatus(upstream.getStatusCode().value());
        for (Map.Entry<String, List<String>> entry : upstream.getHeaders().headerSet()) {
            for (String value : entry.getValue()) {
                response.addHeader(entry.getKey(), value);
            }
        }
        if (upstream.getBody() != null && upstream.getBody().length > 0) {
            response.getOutputStream().write(upstream.getBody());
        }
    }

    private boolean isPrimaryControlPlaneHost(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) {
            return true;
        }
        String hostOnly = hostHeader.split(":")[0].trim().toLowerCase(Locale.ROOT);
        return "localhost".equals(hostOnly)
                || "127.0.0.1".equals(hostOnly)
                || "shipit-backend".equals(hostOnly)
                || hostOnly.isEmpty();
    }
}
