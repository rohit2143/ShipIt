package com.shipit.backend.intelligence.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiagnosisEvidence {

    private long sequenceNumber;
    private String stage;
    private String source;
    private String line;
    private Instant timestamp;
}
