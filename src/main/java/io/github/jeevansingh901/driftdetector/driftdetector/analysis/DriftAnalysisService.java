package io.github.jeevansingh901.driftdetector.analysis;

import io.github.jeevansingh901.driftdetector.ai.ImpactAnalysisService;
import io.github.jeevansingh901.driftdetector.model.AnalysisRequest;
import io.github.jeevansingh901.driftdetector.model.AnalysisResponse;
import io.github.jeevansingh901.driftdetector.model.DriftFinding;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class DriftAnalysisService {
    private final OpenApiDiffService diffService;
    private final ImpactAnalysisService impactAnalysisService;

    public DriftAnalysisService(OpenApiDiffService diffService, ImpactAnalysisService impactAnalysisService) {
        this.diffService = diffService;
        this.impactAnalysisService = impactAnalysisService;
    }

    public AnalysisResponse analyze(AnalysisRequest request) {
        List<DriftFinding> findings = diffService.compare(request.baselineSpec(), request.candidateSpec());
        var impact = impactAnalysisService.generate(findings, request.clientContext(), request.baselineSpec(), request.candidateSpec());
        List<String> suggestedTests = findings.stream().map(f -> switch (f.change()) {
            case "ENDPOINT_REMOVED" -> "Verify clients handle " + f.method() + " " + f.path() + " returning 404 or being unavailable.";
            case "PARAMETER_NOW_REQUIRED" -> "Call " + f.method() + " " + f.path() + " with and without the newly required parameter.";
            case "RESPONSE_FIELD_REMOVED" -> "Verify consumers of " + f.method() + " " + f.path() + " tolerate the removed response field.";
            case "RESPONSE_FIELD_TYPE_CHANGED" -> "Validate client deserialization for the changed response field on " + f.method() + " " + f.path() + ".";
            default -> "Verify clients handle the removed response status for " + f.method() + " " + f.path() + ".";
        }).distinct().toList();
        return new AnalysisResponse(UUID.randomUUID().toString(), findings, impact.summary(), suggestedTests, impact.evidence());
    }
}
