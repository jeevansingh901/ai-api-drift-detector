package com.jeevan.driftdetector.model;

import java.util.List;

public record AnalysisResponse(
        String analysisId,
        List<DriftFinding> findings,
        String impactSummary,
        List<String> suggestedTests,
        List<String> retrievedEvidence) {
}
