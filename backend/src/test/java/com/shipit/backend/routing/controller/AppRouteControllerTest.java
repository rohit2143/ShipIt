package com.shipit.backend.routing.controller;

import com.shipit.backend.auth.security.UserPrincipal;
import com.shipit.backend.common.exception.GlobalExceptionHandler;
import com.shipit.backend.routing.dto.AppRouteResponse;
import com.shipit.backend.routing.service.ReverseProxyService;
import com.shipit.backend.user.entity.Role;
import com.shipit.backend.user.entity.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class AppRouteControllerTest {

    private MockMvc mockMvc;

    @Mock
    private ReverseProxyService reverseProxyService;

    @InjectMocks
    private AppRouteController appRouteController;

    private UUID userId;
    private UUID projectId;
    private UserPrincipal principal;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        principal = new UserPrincipal(
                userId, "Rohit Dev", "rohit@shipit.dev", null, Role.ROLE_USER, UserStatus.ACTIVE, true, List.of()
        );

        HandlerMethodArgumentResolver authResolver = new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.getParameterType().equals(UserPrincipal.class);
            }

            @Override
            public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                          NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
                return principal;
            }
        };

        mockMvc = MockMvcBuilders.standaloneSetup(appRouteController)
                .setCustomArgumentResolvers(authResolver)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/projects/{projectId}/route returns project route metadata")
    void shouldReturnProjectRoute() throws Exception {
        AppRouteResponse response = AppRouteResponse.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .projectName("SyncPad")
                .appIdentifier("syncpad")
                .subdomain("syncpad.shipit.local")
                .subdomainUrl("http://syncpad.shipit.local")
                .proxyUrl("http://localhost:8080/apps/syncpad/")
                .directUrl("http://localhost:10002")
                .targetPort(10002)
                .active(true)
                .build();

        when(reverseProxyService.getProjectRoute(userId, projectId)).thenReturn(response);

        mockMvc.perform(get("/api/v1/projects/{projectId}/route", projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.appIdentifier").value("syncpad"))
                .andExpect(jsonPath("$.data.subdomain").value("syncpad.shipit.local"))
                .andExpect(jsonPath("$.data.proxyUrl").value("http://localhost:8080/apps/syncpad/"));
    }

    @Test
    @DisplayName("PATCH /api/v1/projects/{projectId}/route updates identifier and HTTPS mode")
    void shouldUpdateProjectRoute() throws Exception {
        AppRouteResponse updated = AppRouteResponse.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .appIdentifier("syncpad-live")
                .subdomain("syncpad-live.shipit.local")
                .subdomainUrl("https://syncpad-live.shipit.local")
                .httpsEnabled(true)
                .active(true)
                .build();

        when(reverseProxyService.updateProjectRoute(eq(userId), eq(projectId), any())).thenReturn(updated);

        mockMvc.perform(patch("/api/v1/projects/{projectId}/route", projectId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appIdentifier\":\"syncpad-live\",\"httpsEnabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appIdentifier").value("syncpad-live"))
                .andExpect(jsonPath("$.data.httpsEnabled").value(true));
    }

    @Test
    @DisplayName("GET /api/v1/projects/{projectId}/route/nginx-config returns raw text Nginx config")
    void shouldReturnNginxConfig() throws Exception {
        when(reverseProxyService.getProjectRoute(userId, projectId))
                .thenReturn(AppRouteResponse.builder().appIdentifier("syncpad").build());
        when(reverseProxyService.getNginxConfig(userId, projectId))
                .thenReturn("server { listen 80; server_name syncpad.shipit.local; }");

        mockMvc.perform(get("/api/v1/projects/{projectId}/route/nginx-config", projectId))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string("server { listen 80; server_name syncpad.shipit.local; }"));
    }
}
