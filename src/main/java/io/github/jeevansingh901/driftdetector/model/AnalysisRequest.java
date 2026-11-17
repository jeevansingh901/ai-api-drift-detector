package io.github.jeevansingh901.driftdetector.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnalysisRequest(
        @NotBlank @Size(max = 400000) String baselineSpec,
        @NotBlank @Size(max = 400000) String candidateSpec,
        @Size(max = 4000) String clientContext) {
}
