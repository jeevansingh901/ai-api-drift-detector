# AI API Drift Detector

A Java 21 and Spring Boot API that compares OpenAPI contracts, identifies likely breaking changes, and uses Spring AI with pgvector RAG to ground impact explanations in the submitted specifications.

## Features

- Detects removed operations, newly required parameters, removed response codes, removed response fields, and response field type changes.
- Retrieves relevant snippets from both OpenAPI versions and detected findings with Spring AI and PostgreSQL/pgvector.
- Generates a concise impact explanation and regression test suggestions for developer review.
- Returns the deterministic findings and retrieved evidence alongside the AI response.

The deterministic diff is the source of truth. AI output is advisory and does not change finding severity.

## Requirements

- Java 21
- Maven 3.6.3 or later
- Docker Compose
- Cloudflare Workers AI account for the free cloud profile, or an OpenAI API key with API credits

## Run locally

Start pgvector:

```bash
docker compose up -d
```

### Cloudflare Workers AI (free cloud profile)

Create a Cloudflare API token with Workers AI access and find your account ID. Put both in the ignored local `.env` file (do not edit `.env.example` with secrets), then start the API:

```bash
docker compose up -d
set -a; source .env; set +a
SPRING_PROFILES_ACTIVE=cloudflare mvn spring-boot:run
```

This profile uses Gemma 4 for impact explanations and BGE for embeddings through Cloudflare Workers AI. A profile-specific Spring AI embedding adapter handles Workers AI's embedding response format. Vectors are stored in the separate `vector_store_cloudflare` table (768 dimensions). The Workers Free plan currently includes 10,000 Neurons per day; requests stop after the free daily allowance on the Free plan.

### OpenAI

The default profile uses OpenAI and requires an API key with available API credits:

```bash
export OPENAI_API_KEY='your-key'
mvn spring-boot:run
```

The API listens on `http://localhost:8080`; health check: `GET /actuator/health`.

## Analyze contracts

Send baseline and candidate OpenAPI YAML or JSON as strings:

```bash
curl -X POST http://localhost:8080/api/v1/analyses \
  -H 'Content-Type: application/json' \
  -d '{
    "baselineSpec": "openapi: 3.0.3\ninfo:\n  title: Orders\n  version: 1.0.0\npaths:\n  /orders/{id}:\n    get:\n      responses:\n        '\''200'\'': { description: OK }\n",
    "candidateSpec": "openapi: 3.0.3\ninfo:\n  title: Orders\n  version: 1.1.0\npaths: {}\n",
    "clientContext": "Java clients call GET /orders/{id}."
  }'
```

The response includes `analysisId`, `findings`, `impactSummary`, `suggestedTests`, and `retrievedEvidence`. Requests are limited to 400 KB per OpenAPI spec and 4 KB for client context.

## Configuration

See `.env.example` for configuration names. Compose uses demo-only local database credentials. Keep real keys out of source control and replace the demo database configuration before deployment.

## Data handling

The submitted OpenAPI specs, detected changes, and optional client context are sent to the cloud model configured by the active profile (OpenAI by default, or Cloudflare Workers AI with the cloudflare profile). Retrieved chunks are stored in the configured PostgreSQL/pgvector database. Do not submit confidential contracts unless that transfer is approved for your environment.

## Scope

This is a portfolio MVP. It currently checks operations, required parameters, response codes, and inline response fields. External `$ref` resolution, request-body compatibility, enum/format changes, security scheme changes, and cross-version history are outside the current scope. The demo API has no authentication; add access control and data-retention policies before exposing it beyond a local environment.
