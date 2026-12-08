package com.shipit.backend.routing.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateAppRouteRequest {

    @Size(min = 2, max = 63, message = "App identifier must be between 2 and 63 characters")
    @Pattern(
            regexp = "^[a-z0-9](?:[a-z0-9-]*[a-z0-9])?$",
            message = "App identifier must contain lowercase letters, numbers, and hyphens only"
    )
    private String appIdentifier;

    private Boolean httpsEnabled;
}
