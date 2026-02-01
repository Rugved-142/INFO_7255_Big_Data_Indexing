# INFO 7255 - Big Data Indexing

A RESTful API for managing medical insurance plans with JSON Schema validation, ETag support, and Redis storage.

## 🛠 Tech Stack

| Technology | Purpose |
|------------|---------|
| Java 17 | Programming Language |
| Spring Boot 3.4.1 | REST API Framework |
| Redis | Key-Value Data Store |
| JSON Schema | Payload Validation |
| Docker | Redis Container |
| Maven | Build Tool |

## 📋 Features

- ✅ RESTful API with CRUD operations (Create, Read, Delete)
- ✅ JSON Schema validation for incoming payloads
- ✅ ETag-based conditional read (`If-None-Match` → `304 Not Modified`)
- ✅ Redis key-value storage
- ✅ Proper HTTP status codes
- ✅ API versioning (`/v1/`)

## 🚀 Getting Started

### Prerequisites

- Java 17+
- Maven
- Docker Desktop

### 1. Clone the Repository
```bash
git clone https://github.com/Rugved-142/INFO_7255_Big_Data_Indexing.git
cd INFO_7255_Big_Data_Indexing/bigdata
```

### 2. Start Redis
```bash
docker compose up -d
```

Verify Redis is running:
```bash
docker ps
redis-cli ping   # Should return PONG
```

### 3. Run the Application
```bash
./mvnw spring-boot:run
```

Application starts at: `http://localhost:8080`

## 📡 API Endpoints

| Method | Endpoint | Description | Status Codes |
|--------|----------|-------------|--------------|
| POST | `/api/v1/plan` | Create a new plan | 201, 400, 409 |
| GET | `/api/v1/plan/{objectId}` | Retrieve a plan | 200, 304, 404 |
| DELETE | `/api/v1/plan/{objectId}` | Delete a plan | 204, 404 |

## 📝 API Usage

### Create Plan (POST)
```bash
curl -X POST http://localhost:8080/v1/plan \
  -H "Content-Type: application/json" \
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

**Response:** `201 Created`
```json
{
  "message": "Plan created successfully",
  "objectId": "12xvxc345ssdsds-508"
}
```

### Get Plan (GET)
```bash
curl http://localhost:8080/v1/plan/12xvxc345ssdsds-508
```

**Response:** `200 OK` + `ETag` header + Plan JSON

### Conditional Get (304 Not Modified)
```bash
curl http://localhost:8080/v1/plan/12xvxc345ssdsds-508 \
  -H 'If-None-Match: "<ETag-from-previous-response>"'
```

**Response:** `304 Not Modified` (empty body)

### Delete Plan (DELETE)
```bash
curl -X DELETE http://localhost:8080/v1/plan/12xvxc345ssdsds-508
```

**Response:** `204 No Content`

## 📊 HTTP Status Codes

| Code | Meaning |
|------|---------|
| 200 | OK - Successful GET |
| 201 | Created - Successful POST |
| 204 | No Content - Successful DELETE |
| 304 | Not Modified - ETag matches (conditional GET) |
| 400 | Bad Request - Schema validation failed |
| 404 | Not Found - Plan doesn't exist |
| 409 | Conflict - Plan already exists |

## 📁 Project Structure
```
bigdata/
├── src/main/java/com/example/bigdata/
│   ├── BigdataApplication.java
│   ├── config/
│   │   └── RedisConfig.java
│   ├── controller/
│   │   └── PlanController.java
│   └── service/
│       ├── JsonSchemaValidator.java
│       └── PlanService.java
├── src/main/resources/
│   ├── application.properties
│   └── schema/
│       └── plan-schema.json
├── compose.yaml
└── pom.xml
```

## 🧪 Testing Checklist

| Test | Expected Result |
|------|-----------------|
| POST valid plan | 201 Created |
| POST duplicate plan | 409 Conflict |
| POST invalid JSON | 400 Bad Request |
| GET existing plan | 200 OK + ETag |
| GET with matching ETag | 304 Not Modified |
| GET non-existent plan | 404 Not Found |
| DELETE existing plan | 204 No Content |
| DELETE already deleted | 404 Not Found |

## 👤 Author

**Rugved Gundawar**  
Northeastern University  
INFO 7255 - Advanced Big Data Applications & Indexing
