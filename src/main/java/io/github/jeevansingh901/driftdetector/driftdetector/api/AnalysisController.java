package io.github.jeevansingh901.driftdetector.api;

import io.github.jeevansingh901.driftdetector.analysis.DriftAnalysisService;
import io.github.jeevansingh901.driftdetector.model.AnalysisRequest;
import io.github.jeevansingh901.driftdetector.model.AnalysisResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analyses")
public class AnalysisController {
    private final DriftAnalysisService service;
    public AnalysisController(DriftAnalysisService service) { this.service = service; }

    @PostMapping
    public AnalysisResponse analyze(@Valid @RequestBody AnalysisRequest request) {
        return service.analyze(request);
    }
}
