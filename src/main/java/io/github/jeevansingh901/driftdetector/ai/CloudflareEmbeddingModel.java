package io.github.jeevansingh901.driftdetector.ai;

import tools.jackson.databind.JsonNode;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
@Primary
@Profile("cloudflare")
public class CloudflareEmbeddingModel implements EmbeddingModel {

    private static final int VECTOR_DIMENSIONS = 768;

    private final RestClient restClient;
    private final String model;

    public CloudflareEmbeddingModel(
            RestClient.Builder restClientBuilder,
            @Value("${CLOUDFLARE_ACCOUNT_ID}") String accountId,
            @Value("${CLOUDFLARE_API_TOKEN}") String apiToken,
            @Value("${CLOUDFLARE_EMBEDDING_MODEL:@cf/baai/bge-base-en-v1.5}") String model) {
        this.restClient = restClientBuilder
                .baseUrl("https://api.cloudflare.com/client/v4/accounts/" + accountId + "/ai/v1")
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiToken)
                .build();
        this.model = model;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        JsonNode response = restClient.post()
                .uri("/embeddings")
                .body(Map.of("model", model, "input", request.getInstructions()))
                .retrieve()
                .body(JsonNode.class);

        JsonNode data = response == null ? null : response.path("data");
        if (data == null || !data.isArray()) {
            throw new IllegalStateException("Cloudflare Workers AI returned no embedding data");
        }

        List<Embedding> embeddings = new ArrayList<>();
        for (int i = 0; i < data.size(); i++) {
            JsonNode values = data.get(i).path("embedding");
            if (!values.isArray() || values.size() != VECTOR_DIMENSIONS) {
                throw new IllegalStateException("Cloudflare Workers AI returned an embedding with an unexpected dimension");
            }
            float[] vector = new float[values.size()];
            for (int j = 0; j < values.size(); j++) {
                vector[j] = (float) values.get(j).asDouble();
            }
            embeddings.add(new Embedding(vector, data.get(i).path("index").asInt(i)));
        }

        EmbeddingResponseMetadata metadata = new EmbeddingResponseMetadata();
        metadata.setModel(model);
        return new EmbeddingResponse(embeddings, metadata);
    }

    @Override
    public float[] embed(Document document) {
        return embed(getEmbeddingContent(document));
    }

    @Override
    public int dimensions() {
        return VECTOR_DIMENSIONS;
    }
}
