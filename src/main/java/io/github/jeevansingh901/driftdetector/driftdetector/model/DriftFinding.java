package io.github.jeevansingh901.driftdetector.model;

public record DriftFinding(String method, String path, String change, String severity, String evidence) {
}
