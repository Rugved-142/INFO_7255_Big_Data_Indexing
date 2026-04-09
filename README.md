# INFO 7255 - Big Data Indexing

A RESTful API for managing medical insurance plans with JSON Schema validation, ETag-based conditional operations, decomposed Redis storage, Elasticsearch parent-child indexing, RabbitMQ message queue, and OAuth2 security with Google IDP.

## 🛠 Tech Stack

| Technology | Purpose |
|------------|---------|
| Java 17 | Programming Language |
| Spring Boot 3.4.1 | REST API Framework |
| Redis | Key-Value Data Store (decomposed storage) |
| Elasticsearch 8.17.0 | Parent-Child Search Index |
| Kibana 8.17.0 | Elasticsearch Query UI |
| RabbitMQ 3.13 | Message Queue |
| JSON Schema | Payload Validation |
| Spring Security + OAuth2 | Bearer Token Authentication (RS256) |
| Google IDP | Identity Provider for JWT Signing |
| Docker | Container Orchestration |
| Maven | Build Tool |

## 📋 Features

- ✅ RESTful API with full CRUD operations (Create, Read, Update, Patch, Delete)
- ✅ JSON Schema validation for incoming payloads
- ✅ JSON Merge Patch (RFC 7386) for partial updates
- ✅ ETag-based conditional read (`If-None-Match` → `304 Not Modified`)
- ✅ ETag-based conditional write (`If-Match` → `412 Precondition Failed`)
- ✅ Decomposed Redis key-value storage with parent-child relationships
- ✅ Cascaded delete from both Redis and Elasticsearch
- ✅ Elasticsearch parent-child indexing with `join` field
- ✅ Parent-child search via `has_parent` and `has_child` queries in Kibana
- ✅ PATCH propagation all the way to the Elasticsearch index
- ✅ RabbitMQ message queue for async indexing (API → Queue → Consumer → Elasticsearch)
- ✅ Bearer token authentication with Google IDP (RS256)
- ✅ API versioning (`/v1/`)

## 🏗 Architecture

```
Client Request
    ↓
Spring Boot API (validates JWT, schema, ETags)
    ↓
    ├── Redis (primary store — decomposed objects + relationships)
    └── RabbitMQ (publishes CREATE/UPDATE/DELETE messages)
            ↓
        Queue Consumer (listener)
            ↓
        Elasticsearch (parent-child index — search via Kibana)
```

## 🚀 Getting Started

### Prerequisites

- Java 17+
- Maven
- Docker Desktop
- Google Cloud OAuth2 Credentials (Client ID + Client Secret)

### 1. Clone the Repository
```bash
git clone https://github.com/Rugved-142/INFO_7255_Big_Data_Indexing.git
cd INFO_7255_Big_Data_Indexing/bigdata
```

### 2. Google OAuth2 Setup

1. Go to [Google Cloud Console](https://console.cloud.google.com)
2. Create a new project or select an existing one
3. Navigate to **APIs & Services → OAuth consent screen** → Configure as External
4. Go to **APIs & Services → Credentials → Create Credentials → OAuth client ID**
5. Select **Web application**
6. Add `https://oauth.pstmn.io/v1/callback` as an Authorized redirect URI
7. Copy the **Client ID** and **Client Secret**

### 3. Start All Services
```bash
docker compose up -d
```

This starts Redis, RabbitMQ, Elasticsearch, and Kibana. Verify all are running:
```bash
docker ps
```

You should see 4 containers:
| Container | Port | Purpose |
|-----------|------|---------|
| redis-bigdata | 6379 | Key-value store |
| rabbitmq-bigdata | 5672, 15672 | Message queue + Management UI |
| elasticsearch-bigdata | 9200 | Search index |
| kibana-bigdata | 5601 | Elasticsearch query UI |

Verify services:
```bash
redis-cli ping                       # Should return PONG
curl http://localhost:9200            # Should return ES cluster info
```

- RabbitMQ UI: `http://localhost:15672` (guest / guest)
- Kibana UI: `http://localhost:5601`

### 4. Run the Application
```bash
./mvnw spring-boot:run
```

Application starts at: `http://localhost:8080`

## 🔐 Authentication

All endpoints require a valid Bearer token (JWT) signed by Google using RS256.

### Getting a Token via Postman

1. In Postman, go to the **Authorization** tab of your collection
2. Select **OAuth 2.0** as the type
3. Configure:
   - **Auth URL:** `https://accounts.google.com/o/oauth2/v2/auth`
   - **Access Token URL:** `https://oauth2.googleapis.com/token`
   - **Client ID:** Your Google OAuth2 Client ID
   - **Client Secret:** Your Google OAuth2 Client Secret
   - **Scope:** `openid email profile`
   - **Callback URL:** `https://oauth.pstmn.io/v1/callback`
4. Click **Get New Access Token** → Sign in with Google → **Use Token**

Each request must include the header:
```
Authorization: Bearer <your-jwt-token>
```

Requests without a valid token will receive `401 Unauthorized`.

## 📡 API Endpoints

| Method | Endpoint | Description | Status Codes |
|--------|----------|-------------|--------------|
| POST | `/api/v1/plan` | Create a new plan | 201, 400, 409 |
| GET | `/api/v1/plan/{objectId}` | Retrieve a plan | 200, 304, 404 |
| PUT | `/api/v1/plan/{objectId}` | Full update (requires `If-Match`) | 200, 400, 404, 412 |
| PATCH | `/api/v1/plan/{objectId}` | Partial update via Merge Patch (requires `If-Match`) | 200, 400, 404, 412 |
| DELETE | `/api/v1/plan/{objectId}` | Delete a plan | 204, 404 |

## 📝 API Usage

### Create Plan (POST)
```bash
curl -X POST http://localhost:8080/api/v1/plan \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{
    "planCostShares": {
      "deductible": 2000,
      "_org": "example.com",
      "copay": 23,
      "objectId": "1234vxc2324sdf-501",
      "objectType": "membercostshare"
    },
    "linkedPlanServices": [{
      "linkedService": {
        "_org": "example.com",
        "objectId": "1234520xvc30asdf-502",
        "objectType": "service",
        "name": "Yearly physical"
      },
      "planserviceCostShares": {
        "deductible": 10,
        "_org": "example.com",
        "copay": 0,
        "objectId": "1234512xvc1314asdfs-503",
        "objectType": "membercostshare"
      },
      "_org": "example.com",
      "objectId": "27283xvx9asdff-504",
      "objectType": "planservice"
    }],
    "_org": "example.com",
    "objectId": "12xvxc345ssdsds-508",
    "objectType": "plan",
    "planType": "inNetwork",
    "creationDate": "12-12-2017"
  }'
```

**Response:** `201 Created` + `ETag` header
```json
{
  "message": "Plan created successfully",
  "objectId": "12xvxc345ssdsds-508"
}
```

### Get Plan (GET)
```bash
curl http://localhost:8080/api/v1/plan/12xvxc345ssdsds-508 \
  -H "Authorization: Bearer <token>"
```

**Response:** `200 OK` + `ETag` header + Plan JSON

### Conditional Get (304 Not Modified)
```bash
curl http://localhost:8080/api/v1/plan/12xvxc345ssdsds-508 \
  -H "Authorization: Bearer <token>" \
  -H 'If-None-Match: "<ETag-from-previous-response>"'
```

**Response:** `304 Not Modified` (empty body)

### Update Plan - Full Replace (PUT)
```bash
curl -X PUT http://localhost:8080/api/v1/plan/12xvxc345ssdsds-508 \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -H 'If-Match: "<ETag-from-GET>"' \
  -d '{ ... full plan JSON with changes ... }'
```

**Response:** `200 OK` + new `ETag` header

### Patch Plan - Partial Update (PATCH)
```bash
curl -X PATCH http://localhost:8080/api/v1/plan/12xvxc345ssdsds-508 \
  -H "Content-Type: application/merge-patch+json" \
  -H "Authorization: Bearer <token>" \
  -H 'If-Match: "<ETag-from-GET>"' \
  -d '{
    "planType": "inNetwork"
  }'
```

**Response:** `200 OK` + new `ETag` header

### Delete Plan (DELETE)
```bash
curl -X DELETE http://localhost:8080/api/v1/plan/12xvxc345ssdsds-508 \
  -H "Authorization: Bearer <token>"
```

**Response:** `204 No Content`

## 🔍 Elasticsearch Parent-Child Search

Search is done directly via Kibana Dev Tools at `http://localhost:5601`. No custom search API is needed.

### Index Structure

The `plans` index uses a `join` field to model the hierarchy:

```
plan
├── membercostshare (child of plan)
└── planservice (child of plan)
    ├── linkedservice (child of planservice)
    └── planservicecostshare (child of planservice)
```

All documents within a plan share the same `routing` key (the plan's `objectId`), which ensures parent and child documents reside on the same shard.

### Example Queries (Kibana Dev Tools)

**Get all indexed documents:**
```
GET /plans/_search
{
  "query": {
    "match_all": {}
  }
}
```

**Find children of a plan (has_parent):**
```
GET /plans/_search
{
  "query": {
    "has_parent": {
      "parent_type": "plan",
      "query": {
        "match_all": {}
      }
    }
  }
}
```

**Find plans with a membercostshare deductible > 1000 (has_child):**
```
GET /plans/_search
{
  "query": {
    "has_child": {
      "type": "membercostshare",
      "query": {
        "range": {
          "deductible": { "gt": 1000 }
        }
      }
    }
  }
}
```

**Get a specific child document:**
```
GET /plans/_doc/1234vxc2324sdf-501?routing=12xvxc345ssdsds-508
```

## 📊 HTTP Status Codes

| Code | Meaning |
|------|---------|
| 200 | OK - Successful GET / PUT / PATCH |
| 201 | Created - Successful POST |
| 204 | No Content - Successful DELETE |
| 304 | Not Modified - ETag matches (conditional GET) |
| 400 | Bad Request - Schema validation failed |
| 401 | Unauthorized - Missing or invalid Bearer token |
| 404 | Not Found - Plan doesn't exist |
| 409 | Conflict - Plan already exists (POST) |
| 412 | Precondition Failed - ETag mismatch (conditional write) |
| 415 | Unsupported Media Type - Wrong Content-Type for PATCH |

## 📁 Project Structure
```
bigdata/
├── src/main/java/com/example/bigdata/
│   ├── BigdataApplication.java
│   ├── config/
│   │   ├── RedisConfig.java
│   │   ├── SecurityConfig.java
│   │   ├── RabbitMQConfig.java
│   │   └── ElasticsearchConfig.java
│   ├── controller/
│   │   └── PlanController.java
│   └── service/
│       ├── JsonSchemaValidator.java
│       ├── PlanService.java
│       ├── MessagePublisher.java
│       ├── MessageConsumer.java
│       └── ElasticsearchIndexService.java
├── src/main/resources/
│   ├── application.properties
│   └── schema/
│       └── plan-schema.json
├── compose.yaml
└── pom.xml
```

## 🧪 Testing Checklist

### API Tests (Postman)

| Test | Expected Result |
|------|-----------------|
| Any request without Bearer token | 401 Unauthorized |
| POST valid plan | 201 Created + ETag |
| POST duplicate plan | 409 Conflict |
| POST invalid JSON | 400 Bad Request |
| GET existing plan | 200 OK + ETag |
| GET with matching ETag (`If-None-Match`) | 304 Not Modified |
| GET non-existent plan | 404 Not Found |
| PUT with valid `If-Match` ETag | 200 OK + new ETag |
| PUT with stale ETag | 412 Precondition Failed |
| PUT with invalid JSON | 400 Bad Request |
| PUT with mismatched objectId | 400 Bad Request |
| PATCH with valid `If-Match` ETag | 200 OK + new ETag |
| PATCH with stale ETag | 412 Precondition Failed |
| PATCH with wrong Content-Type | 415 Unsupported Media Type |
| PATCH that breaks schema after merge | 400 Bad Request |
| DELETE existing plan | 204 No Content |
| DELETE non-existent plan | 404 Not Found |

### Redis Tests (redis-cli)

| Test | Expected Result |
|------|-----------------|
| `KEYS "*"` after POST | 7 keys (5 objects + 2 children sets) |
| `GET "plan:..."` | Flat fields only (no nested objects) |
| `SMEMBERS "plan:...:children"` | Child relationships with field names |
| `KEYS "*"` after DELETE | (empty array) |

### Elasticsearch Tests (Kibana Dev Tools)

| Test | Expected Result |
|------|-----------------|
| `match_all` after POST | 5 documents with parent-child join fields |
| `has_parent` query | Returns direct children of plan |
| `has_child` query | Returns plan matching child criteria |
| PATCH then check specific doc | Updated fields visible in index |
| `match_all` after DELETE | 0 hits |

### RabbitMQ Tests

| Test | Expected Result |
|------|-----------------|
| POST a plan | Console: `>>> CREATE received — indexing to Elasticsearch` |
| PUT/PATCH a plan | Console: `>>> UPDATE received — re-indexing to Elasticsearch` |
| DELETE a plan | Console: `>>> DELETE received — removing from Elasticsearch` |
| RabbitMQ UI (`localhost:15672`) | Connections: 1, Queues: 1, Consumers: 1 |

## 👤 Author

**Rugved Gundawar**
Northeastern University
INFO 7255 - Advanced Big Data Applications & Indexing
