package io.github.jeevansingh901.driftdetector.ai;

import io.github.jeevansingh901.driftdetector.model.DriftFinding;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ImpactAnalysisService {
    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public ImpactAnalysisService(ChatClient.Builder chatClientBuilder, VectorStore vectorStore) {
        this.chatClient = chatClientBuilder.build();
        this.vectorStore = vectorStore;
    }

    public Analysis generate(List<DriftFinding> findings, String clientContext, String baselineSpec, String candidateSpec) {
        if (findings.isEmpty()) return new Analysis("No breaking changes were detected by the configured checks.", List.of());
        String analysisId = UUID.randomUUID().toString();
        List<String> evidence;
        List<Document> docs = new java.util.ArrayList<>();
        addSpecChunks(docs, baselineSpec, "baseline", analysisId);
        addSpecChunks(docs, candidateSpec, "candidate", analysisId);
        findings.forEach(f -> docs.add(new Document(
                f.method() + " " + f.path() + " | " + f.change() + " | " + f.severity() + " | " + f.evidence(),
                Map.of("analysisId", analysisId, "source", "detected-change", "endpoint", f.method() + " " + f.path(), "severity", f.severity()))));
        vectorStore.add(docs);
        String query = "client impact and migration risk for " + findings.stream()
                .map(f -> f.method() + " " + f.path() + " " + f.change()).reduce((a, b) -> a + "; " + b).orElse("");
        evidence = vectorStore.similaritySearch(SearchRequest.builder().query(query).topK(5)
                        .filterExpression("analysisId == '" + analysisId + "'").build())
                .stream().map(d -> String.valueOf(d.getMetadata().getOrDefault("source", "api-spec"))
                        + ": " + d.getText()).toList();
        String context = (clientContext == null || clientContext.isBlank()) ? "No client details supplied." : clientContext;
        String answer = chatClient.prompt()
                .system("You are a cautious API compatibility reviewer. Use only the supplied findings and retrieved evidence. "
                        + "Do not invent consumers or undocumented behavior. Separate confirmed changes from possible impact. "
                        + "Give a concise impact summary and a short numbered list of regression tests. If evidence is insufficient, say so.")
                .user("Client context: " + context + "\n\nDetected changes:\n" + findings
                        + "\n\nRetrieved evidence:\n" + evidence)
                .call().content();
        return new Analysis(answer == null ? "The model returned no impact summary." : answer, evidence);
    }

    private void addSpecChunks(List<Document> docs, String spec, String version, String analysisId) {
        int chunkSize = 1800;
        for (int start = 0, chunk = 1; start < spec.length(); start += chunkSize, chunk++) {
            int end = Math.min(spec.length(), start + chunkSize);
            docs.add(new Document(spec.substring(start, end), Map.of(
                    "analysisId", analysisId, "source", version + "-openapi", "chunk", chunk)));
        }
    }

    public record Analysis(String summary, List<String> evidence) { }
}
