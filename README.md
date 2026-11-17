# AI API Drift Detector

A Java 21 / Spring Boot service that compares two OpenAPI documents, flags likely breaking changes, drafts regression checks, and uses Spring AI with a pgvector-backed retrieval flow to ground an impact explanation in the submitted API specifications and detected changes.

## What it detects

- Removed operations (high severity)
- Newly required parameters (high severity)
- Removed response status codes (medium severity)
- Removed response fields and changed response field types (high severity)

The deterministic diff is the source of the findings. The LLM only explains likely impact and never changes severity or invents a finding. Retrieved snippets are returned in `retrievedEvidence` for review. Treat AI output as a review aid, not an approval to ship a contract change.

## Run locally

Requirements: Java 21, Maven 3.6.3+, Docker Compose, and an OpenAI API key for embeddings and generated impact analysis.

1. Start PostgreSQL with pgvector:

   ```bash
   docker compose up -d
   ```

2. Export your key (never commit it):

   ```bash
   export OPENAI_API_KEY='your-key'
   ```

3. Start the service:

   ```bash
   mvn spring-boot:run
   ```

The API listens on `http://localhost:8080`. Health is at `/actuator/health`.

## Analyze two contracts

```bash
curl -s http://localhost:8080/api/v1/analyses \
  -H 'Content-Type: application/json' \
  -d @- <<'JSON'
{
  "baselineSpec": "openapi: 3.0.3\ninfo:\n  title: Orders\n  version: 1.0.0\npaths:\n  /orders/{id}:\n    get:\n      parameters:\n        - name: id\n          in: path\n          required: true\n          schema: { type: string }\n      responses:\n        '200':\n          description: OK\n          content:\n            application/json:\n              schema:\n                type: object\n                properties:\n                  id: { type: string }\n                  status: { type: string }\n",
  "candidateSpec": "openapi: 3.0.3\ninfo:\n  title: Orders\n  version: 1.1.0\npaths:\n  /orders/{id}:\n    get:\n      parameters:\n        - name: id\n          in: path\n          required: true\n          schema: { type: string }\n        - name: tenantId\n          in: query\n          required: true\n          schema: { type: string }\n      responses:\n        '200':\n          description: OK\n          content:\n            application/json:\n              schema:\n                type: object\n                properties:\n                  id: { type: string }\n",
  "clientContext": "Java clients consume the status field and call this endpoint with only the path ID."
}
JSON
```

The response contains findings, an AI impact summary, suggested regression checks, and retrieved evidence snippets. The AI summary requires a valid OpenAI key and a running pgvector database.

## Configuration

See `.env.example` for the environment variable names. The default local database credentials are intended only for local development. Set production secrets outside source control and replace the demo database configuration before deployment.

## Data handling

The analysis submits each API specification and detected findings to the configured OpenAI chat and embedding models. Do not use confidential contracts unless that data transfer is approved for your environment. The submitted chunks are stored in the configured PostgreSQL/pgvector database.

## Current scope and limitations

This is a portfolio MVP, not a full OpenAPI compatibility engine. It compares operations, required parameters, response codes, and inline response fields. Complex `$ref` edge cases, request-body schema compatibility, enum/format changes, authentication/security-scheme changes, callbacks, and cross-version history are not yet covered. The vector collection currently holds per-analysis documents in Postgres; configure retention/cleanup before using it with sensitive or long-lived production contracts. No authentication is included in this demo API.
