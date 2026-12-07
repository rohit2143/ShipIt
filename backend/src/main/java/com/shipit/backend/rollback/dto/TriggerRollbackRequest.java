package com.shipit.backend.rollback.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TriggerRollbackRequest {

    @Size(max = 500, message = "Rollback reason must not exceed 500 characters")
    private String reason;
}
