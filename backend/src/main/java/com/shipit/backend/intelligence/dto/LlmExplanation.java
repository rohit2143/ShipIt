package com.shipit.backend.intelligence.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LlmExplanation {

    /**
     * GENERATED | DISABLED | UNAVAILABLE
     */
    private String status;
    private String provider;
    private String model;
    private String narrative;
    private List<String> actionableSteps;
    private String note;
    private Instant generatedAt;
}
