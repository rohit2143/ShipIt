package com.shipit.backend.routing.controller;

import com.shipit.backend.auth.security.UserPrincipal;
import com.shipit.backend.common.response.ApiResponse;
import com.shipit.backend.routing.dto.AppRouteResponse;
import com.shipit.backend.routing.dto.UpdateAppRouteRequest;
import com.shipit.backend.routing.service.ReverseProxyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AppRouteController {

    private final ReverseProxyService reverseProxyService;

    @GetMapping("/routes")
    public ResponseEntity<ApiResponse<List<AppRouteResponse>>> listUserRoutes(
            @AuthenticationPrincipal UserPrincipal currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reverseProxyService.listUserRoutes(currentUser.getId())
        ));
    }

    @GetMapping("/projects/{projectId}/route")
    public ResponseEntity<ApiResponse<AppRouteResponse>> getProjectRoute(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID projectId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                reverseProxyService.getProjectRoute(currentUser.getId(), projectId)
        ));
    }

    @PatchMapping("/projects/{projectId}/route")
    public ResponseEntity<ApiResponse<AppRouteResponse>> updateProjectRoute(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID projectId,
            @Valid @RequestBody UpdateAppRouteRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Application route updated successfully",
                reverseProxyService.updateProjectRoute(currentUser.getId(), projectId, request)
        ));
    }

    @PostMapping("/projects/{projectId}/route/sync")
    public ResponseEntity<ApiResponse<AppRouteResponse>> syncProjectRoute(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID projectId
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                "Reverse proxy route synchronized",
                reverseProxyService.forceSyncProjectRoute(currentUser.getId(), projectId)
        ));
    }

    @GetMapping(value = "/projects/{projectId}/route/nginx-config", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getNginxConfig(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID projectId
    ) {
        AppRouteResponse route = reverseProxyService.getProjectRoute(currentUser.getId(), projectId);
        String config = reverseProxyService.getNginxConfig(currentUser.getId(), projectId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + route.getAppIdentifier() + ".conf\"")
                .contentType(MediaType.parseMediaType("text/plain; charset=UTF-8"))
                .body(config);
    }
}
