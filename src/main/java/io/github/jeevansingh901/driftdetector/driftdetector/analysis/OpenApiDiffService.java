package io.github.jeevansingh901.driftdetector.analysis;

import io.github.jeevansingh901.driftdetector.model.DriftFinding;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class OpenApiDiffService {
    private static final Set<PathItem.HttpMethod> METHODS = Set.of(
            PathItem.HttpMethod.GET, PathItem.HttpMethod.POST, PathItem.HttpMethod.PUT,
            PathItem.HttpMethod.PATCH, PathItem.HttpMethod.DELETE, PathItem.HttpMethod.OPTIONS,
            PathItem.HttpMethod.HEAD, PathItem.HttpMethod.TRACE);

    public List<DriftFinding> compare(String baselineText, String candidateText) {
        var baseline = parse(baselineText, "baseline");
        var candidate = parse(candidateText, "candidate");
        List<DriftFinding> findings = new ArrayList<>();
        if (baseline.getPaths() == null) return List.of();

        baseline.getPaths().forEach((path, oldItem) -> {
            for (PathItem.HttpMethod method : METHODS) {
                Operation oldOperation = oldItem.readOperationsMap().get(method);
                if (oldOperation == null) continue;
                Operation newOperation = candidate.getPaths() == null ? null :
                        candidate.getPaths().getOrDefault(path, new PathItem()).readOperationsMap().get(method);
                String verb = method.name();
                if (newOperation == null) {
                    findings.add(new DriftFinding(verb, path, "ENDPOINT_REMOVED", "HIGH",
                            verb + " " + path + " existed in the baseline but is missing from the candidate."));
                    continue;
                }
                compareRequiredParameters(path, verb, oldOperation, newOperation, findings);
                compareResponses(path, verb, oldOperation, newOperation, findings);
            }
        });
        return List.copyOf(findings);
    }

    private void compareRequiredParameters(String path, String method, Operation oldOp, Operation newOp,
                                          List<DriftFinding> findings) {
        Map<String, Boolean> oldRequired = new LinkedHashMap<>();
        if (oldOp.getParameters() != null) oldOp.getParameters().forEach(p ->
                oldRequired.put(p.getIn() + ":" + p.getName(), Boolean.TRUE.equals(p.getRequired())));
        if (newOp.getParameters() == null) return;
        newOp.getParameters().forEach(p -> {
            String key = p.getIn() + ":" + p.getName();
            if (Boolean.TRUE.equals(p.getRequired()) && !Boolean.TRUE.equals(oldRequired.get(key))) {
                findings.add(new DriftFinding(method, path, "PARAMETER_NOW_REQUIRED", "HIGH",
                        "Parameter " + key + " is newly required; existing clients may omit it."));
            }
        });
    }

    private void compareResponses(String path, String method, Operation oldOp, Operation newOp,
                                  List<DriftFinding> findings) {
        if (oldOp.getResponses() == null || newOp.getResponses() == null) return;
        oldOp.getResponses().forEach((status, oldResponse) -> {
            var newResponse = newOp.getResponses().get(status);
            if (newResponse == null) {
                findings.add(new DriftFinding(method, path, "RESPONSE_REMOVED", "MEDIUM",
                        "Response status " + status + " was removed; clients may depend on it."));
                return;
            }
            if (oldResponse.getContent() == null || newResponse.getContent() == null) return;
            oldResponse.getContent().forEach((mediaType, oldMedia) -> {
                var newMedia = newResponse.getContent().get(mediaType);
                if (newMedia == null || oldMedia.getSchema() == null || newMedia.getSchema() == null) return;
                compareSchema(path, method, status, "", oldMedia.getSchema(), newMedia.getSchema(), findings);
            });
        });
    }

    private void compareSchema(String path, String method, String status, String prefix,
                               Schema<?> oldSchema, Schema<?> newSchema, List<DriftFinding> findings) {
        Map<String, Schema> oldProps = oldSchema.getProperties();
        Map<String, Schema> newProps = newSchema.getProperties();
        if (oldProps == null) oldProps = Map.of();
        if (newProps == null) newProps = Map.of();
        for (String name : oldProps.keySet()) {
            String property = prefix.isBlank() ? name : prefix + "." + name;
            Schema<?> oldProperty = oldProps.get(name);
            Schema<?> newProperty = newProps.get(name);
            if (newProperty == null) {
                findings.add(new DriftFinding(method, path, "RESPONSE_FIELD_REMOVED", "HIGH",
                        "Response " + status + " no longer contains field " + property + "."));
            } else if (oldProperty.getType() != null && newProperty.getType() != null
                    && !oldProperty.getType().equals(newProperty.getType())) {
                findings.add(new DriftFinding(method, path, "RESPONSE_FIELD_TYPE_CHANGED", "HIGH",
                        "Response field " + property + " changed type from " + oldProperty.getType()
                                + " to " + newProperty.getType() + "."));
            } else if (oldProperty.getProperties() != null && newProperty.getProperties() != null) {
                compareSchema(path, method, status, property, oldProperty, newProperty, findings);
            }
        }
    }

    private io.swagger.v3.oas.models.OpenAPI parse(String text, String label) {
        ParseOptions options = new ParseOptions();
        options.setResolve(false);
        var result = new OpenAPIV3Parser().readContents(text, null, options);
        if (result == null || result.getOpenAPI() == null || result.getMessages() != null
                && result.getMessages().stream().anyMatch(m -> m.toLowerCase().contains("error"))) {
            String details = result == null || result.getMessages() == null ? "empty parser result"
                    : String.join("; ", result.getMessages());
            throw new IllegalArgumentException("Could not parse " + label + " OpenAPI document: " + details);
        }
        return result.getOpenAPI();
    }
}
