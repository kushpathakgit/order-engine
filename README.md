 <div align="center">

# ⚡ ORDER ENGINE

### Distributed Order Processing & Inventory Management System

**A concurrency-safe, event-driven order processing platform built with Java 21, Spring Boot, Redis, PostgreSQL, and Apache Kafka.**

[![Java](https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=for-the-badge&logo=springboot)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?style=for-the-badge&logo=postgresql)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis)](https://redis.io/)
[![Kafka](https://img.shields.io/badge/Apache_Kafka-4.1.1-231F20?style=for-the-badge&logo=apachekafka)](https://kafka.apache.org/)

[![React](https://img.shields.io/badge/React-TypeScript-3178C6?style=for-the-badge&logo=react)](https://react.dev/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker)](https://www.docker.com/)
[![Maven](https://img.shields.io/badge/Maven-Build-C71A36?style=for-the-badge&logo=apachemaven)](https://maven.apache.org/)

[Overview](#-overview) • [Features](#-key-features) • [Architecture](#-system-architecture) • [Benchmark](#-concurrency-benchmark) • [Testing](#-testing-and-verification) • [Getting Started](#-getting-started)

[GitHub Repository](https://github.com/kushpathakgit/order-engine) • [Portfolio](https://portfolio-umber-pi-51.vercel.app/)

</div>

---

## 📌 Overview

**Order Engine** is a full-stack distributed order processing and inventory management system designed to handle concurrent purchase requests while maintaining inventory consistency.

Consider a flash-sale scenario where 50 customers simultaneously attempt to purchase the last 50 units of a product.

The system must ensure:

- No inventory overselling under concurrent requests.
- Atomic stock reservation across competing requests.
- Duplicate requests do not create duplicate orders.
- Database transactions and Kafka events remain consistent.
- Failed operations can be retried, compensated, or recovered.
- Order processing remains reliable despite asynchronous execution.

Order Engine addresses these challenges using Redis atomic operations, PostgreSQL transactions, Apache Kafka, and Spring Boot.

## ✨ Key Features

| Feature | Implementation |
|---|---|
| Atomic Inventory Reservation | Redis Lua Scripts |
| Distributed Locking | Redis-based distributed coordination |
| Overselling Prevention | Atomic stock reservation |
| Request Idempotency | Idempotency keys |
| Consumer Idempotency | Duplicate event protection |
| Event-Driven Processing | Apache Kafka |
| Reliable Event Publishing | Transactional Outbox Pattern |
| Failure Recovery | Compensation and recovery workers |
| Retry Handling | Kafka consumer retries |
| Dead Letter Processing | Dead Letter Topic (DLT) |
| Reservation Lifecycle | Pending, reserved, confirmed, released |
| Inventory Synchronization | PostgreSQL and Redis reconciliation |
| Product Management | REST APIs |
| Management Dashboard | React + TypeScript |
| Integration Testing | Testcontainers |
| Load Testing | Custom Java HTTP benchmark |

---

## 🏗️ System Architecture

The system separates synchronous request acceptance from asynchronous order processing.

```mermaid
flowchart TB
    U(["Users"])
    FE["React + TypeScript Frontend"]
    API["Spring Boot REST API"]

    REDIS[("Redis 7")]
    DB[("PostgreSQL 17")]
    KAFKA[("Apache Kafka")]

    INV["Atomic Inventory Reservation"]
    OUT["Transactional Outbox"]
    PUB["Outbox Publisher"]
    WORKER["Order Processing Consumer"]

    STATUS["Request Status Management"]
    RECOVERY["Recovery & Compensation"]
    DLT["Dead Letter Topic"]

    U --> FE
    FE --> API

    API --> INV
    INV --> REDIS

    API --> DB
    API --> OUT
    OUT --> DB

    DB --> PUB
    PUB --> KAFKA

    KAFKA --> WORKER
    WORKER --> DB
    WORKER --> STATUS
    STATUS --> REDIS

    WORKER --> RECOVERY
    RECOVERY --> REDIS
    RECOVERY --> DB

    KAFKA -.-> DLT

    style API fill:#14532d,color:#fff
    style REDIS fill:#991b1b,color:#fff
    style DB fill:#1d4ed8,color:#fff
    style KAFKA fill:#713f12,color:#fff
    style WORKER fill:#164e63,color:#fff
```

### Technology Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| Backend | Spring Boot |
| Frontend | React, TypeScript |
| Database | PostgreSQL 17 |
| Caching & Coordination | Redis 7 |
| Message Broker | Apache Kafka 4.1.1 |
| API Communication | REST, Axios |
| Server State | TanStack Query |
| Containerization | Docker, Docker Compose |
| Build Tool | Maven |
| Integration Testing | Testcontainers |
| Benchmarking | Custom Java HTTP Client |

---

## 🔄 Order Processing Workflow

Order Engine uses asynchronous processing to separate request acceptance from final order creation.

### Request Lifecycle

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant API as Spring Boot API
    participant Redis
    participant DB as PostgreSQL
    participant Kafka
    participant Worker as Order Worker

    User->>API: Submit order + Idempotency Key
    API->>Redis: Atomically reserve inventory

    alt Insufficient inventory
        Redis-->>API: Reservation rejected
        API-->>User: Insufficient stock
    else Inventory available
        Redis-->>API: Reservation successful
        API->>DB: Persist outbox event
        API-->>User: 202 Accepted + Request ID

        DB->>Kafka: Publish outbox event
        Kafka->>Worker: Consume event

        Worker->>DB: Confirm reservation and create order
        Worker->>Redis: Update request status

        User->>API: Poll request status
        API-->>User: COMPLETED + Order ID
    end
```

### Execution Steps

1. **Request Submission:** Client submits a product ID, quantity, and idempotency key.
2. **Inventory Reservation:** Redis Lua scripts atomically validate and reserve available inventory.
3. **Outbox Persistence:** The application persists the order request event in PostgreSQL.
4. **Request Acceptance:** The API returns `202 Accepted` with a request ID.
5. **Event Publishing:** The Outbox Publisher publishes pending events to Kafka.
6. **Asynchronous Processing:** Kafka consumers process accepted order requests.
7. **Order Persistence:** The worker confirms reservations and persists orders.
8. **Status Management:** The request transitions to `COMPLETED` or an appropriate failure state.
9. **Failure Recovery:** Retry, compensation, reservation expiration, and recovery mechanisms handle failures.

---

## ⚡ Concurrency Benchmark

One of the primary objectives of Order Engine is to handle simultaneous purchase attempts without overselling inventory.

To validate this behavior, a custom Java HTTP benchmark was implemented using Java's HTTP Client.

### Benchmark Scenario

| Parameter | Value |
|---|---:|
| Product | Java Benchmark Product |
| Product ID | 16 |
| Initial Inventory | 50 units |
| Concurrent Buyers | 50 |
| Quantity per Buyer | 1 |
| Total Requested Quantity | 50 |

### Verified Benchmark Results

<details>
<summary><strong>View benchmark results (50 concurrent buyers)</strong></summary>

| Metric | Result |
|---|---:|
| Total Buyers | 50 |
| HTTP 202 Accepted | 50 |
| Submission Errors | 0 |
| Completed Orders | 50 |
| Failed Orders | 0 |
| Timed-out Orders | 0 |
| HTTP 503 Retry Responses | 88 |
| Submission Duration | 1.23 seconds |
| Submission Throughput | 40.52 buyers/sec |

**First-attempt HTTP latency:**

| Metric | Latency |
|---|---:|
| Average | 77.09 ms |
| p50 | 76.86 ms |
| p95 | 85.88 ms |
| p99 | 86.25 ms |

**Logical request latency:**

| Metric | Latency |
|---|---:|
| Average | 363.47 ms |

HTTP 503 responses were retried by the benchmark client. They did not result in permanently rejected logical requests.

</details>

### Database-Level Verification

The benchmark results were independently verified against PostgreSQL.

**1. Inventory Consistency**

| Storage | Remaining Inventory |
|---|---:|
| PostgreSQL | 0 |
| Redis | 0 |

Both inventory stores reported zero remaining units after processing all 50 purchases.

**2. Order Persistence**

| Verification | Result |
|---|---:|
| Persisted Orders | 50 |
| Total Ordered Quantity | 50 |
| Confirmed Orders | 50 |
| Total Order Value | 49,950 |

**3. Transactional Outbox Verification**

The PostgreSQL outbox table was queried for product ID 16.

| Event Type | Status | Event Count |
|---|---|---:|
| ORDER_REQUESTED | PUBLISHED | 50 |
| ORDER_CREATED | PUBLISHED | 50 |

This verifies that the corresponding request and order-created events were persisted and successfully published for the benchmarked orders.

**Benchmark conclusion:** All 50 logical purchase requests completed successfully, with no failed orders and no inventory overselling in the tested scenario.

*These results represent a local benchmark under the specified configuration, not a production-scale capacity claim.*

---

## 🧠 Distributed Systems Engineering

### 1. Atomic Inventory Management

Redis Lua scripts perform stock validation and reservation atomically.

This prevents concurrent requests from independently consuming the same available inventory.

### 2. Distributed Locking

Redis-based distributed coordination protects critical inventory operations.

The implementation also uses database locking and a consistent lock acquisition order to reduce race conditions.

### 3. Idempotency

Idempotency keys protect the order request API from duplicate submissions.

Consumer-side idempotency prevents duplicate event deliveries from executing the same business operation repeatedly.

### 4. Transactional Outbox Pattern

Business events are persisted in PostgreSQL within the corresponding database transaction.

A separate publisher forwards pending events to Kafka, addressing the dual-write problem.

### 5. Failure Recovery

Redis and PostgreSQL do not participate in a shared atomic transaction.

Compensation and recovery workers handle interrupted reservation workflows, inventory restoration, and expired reservations.

### 6. Dead Letter Processing

Events that exhaust their retry attempts can be routed to a Dead Letter Topic for isolation and further handling.

### 7. Inventory Reconciliation

Reconciliation mechanisms compare inventory values between PostgreSQL and Redis to identify inconsistencies.

---

## 🧪 Testing and Verification

Order Engine includes integration testing, concurrency validation, persistence verification, and containerized environment checks.

### Automated Testing

- Integration tests for important order processing workflows.
- Redis distributed-lock and atomic inventory tests.
- Transactional Outbox tests.
- Kafka event-processing and duplicate-effect verification.
- Reservation and recovery workflow validation.

Run the Maven test suite:

```bash
./mvnw test
```

Run the complete Maven verification lifecycle:

```bash
./mvnw clean verify
```

### Concurrency Testing

A custom Java benchmark was used to simulate simultaneous buyers.

**Test command:**

```bash
java scripts/OrderEngineBenchmark.java 16 50 1
```

Arguments:

```text
<Product ID> <Concurrent Buyers> <Quantity Per Buyer>
```

The benchmark:

- Submits concurrent HTTP order requests.
- Handles retryable HTTP 503 responses.
- Collects request IDs.
- Polls asynchronous request statuses.
- Measures submission throughput and latency.
- Reports completed, failed, and timed-out requests.

### Database Verification

PostgreSQL queries were used to validate order persistence:

```sql
SELECT
    COUNT(*) AS total_orders,
    SUM(quantity) AS total_quantity,
    SUM(quantity * price) AS total_revenue
FROM customer_orders
WHERE product_id = 16;
```

Verify published outbox events:

```sql
SELECT
    event_type,
    status,
    COUNT(*) AS event_count
FROM outbox_events
WHERE payload->>'productId' = '16'
GROUP BY event_type, status
ORDER BY event_type, status;
```

### Infrastructure Verification

The complete Docker Compose environment was validated with all application services running:

- Spring Boot backend
- React frontend
- PostgreSQL
- Redis
- Apache Kafka

Container health and application accessibility were checked using:

```bash
docker compose ps
```

---

## 📂 Project Structure

```text
order-engine/
│
├── src/
│   ├── main/
│   │   ├── java/com/orderengine/
│   │   │   ├── config/
│   │   │   ├── controller/
│   │   │   ├── dto/
│   │   │   ├── entity/
│   │   │   ├── repository/
│   │   │   ├── service/
│   │   │   └── ...
│   │   │
│   │   └── resources/
│   │
│   └── test/
│
├── frontend/
│   └── src/
│       ├── api/
│       ├── components/
│       ├── pages/
│       └── types/
│
├── scripts/
│   └── OrderEngineBenchmark.java
│
├── Dockerfile
├── docker-compose.yml
├── pom.xml
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites

- Java 21
- Docker Desktop
- Docker Compose
- Git

PostgreSQL, Redis, and Kafka are managed through Docker Compose.

### 1. Clone the Repository

```bash
git clone https://github.com/kushpathakgit/order-engine.git

cd order-engine
```

### 2. Configure Environment Variables

Create a `.env` file in the project root.

```env
DB_USERNAME=admin
DB_PASSWORD=your_secure_password
```

Use values consistent with your Docker Compose configuration.

Never commit credentials or your `.env` file.

### 3. Start the Application

```bash
docker compose up -d --build
```

Check running containers:

```bash
docker compose ps
```

### 4. Access the Application

| Component | Address |
|---|---|
| Frontend | http://localhost:8081 |
| Backend | http://localhost:8080 |
| PostgreSQL | localhost:5432 |
| Redis | localhost:6379 |
| Kafka | localhost:9092 |

### 5. View Application Logs

```bash
docker compose logs -f
```

Backend logs:

```bash
docker compose logs -f backend
```

### 6. Stop the Application

```bash
docker compose down
```

To remove persistent database, Redis, and Kafka volumes:

```bash
docker compose down -v
```

**Warning:** This deletes persisted application data.

---

## 🔌 API Usage

### Submit an Order

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-order-001" \
  -d '{
    "productId": 13,
    "quantity": 1
  }'
```

Example response:

```json
{
  "requestId": "YOUR-REQUEST-ID",
  "status": "PENDING",
  "orderId": null
}
```

### Check Order Status

```bash
curl http://localhost:8080/api/orders/requests/YOUR-REQUEST-ID
```

Example completed response:

```json
{
  "requestId": "YOUR-REQUEST-ID",
  "status": "COMPLETED",
  "orderId": 33
}
```

Actual IDs and response values may differ.

---

## 🛣️ Project Scope

### Implemented

- Product management APIs.
- Inventory reservation and confirmation.
- Atomic Redis stock operations.
- Distributed locking.
- Asynchronous order processing.
- Kafka producers and consumers.
- Transactional Outbox Pattern.
- Request and consumer idempotency.
- Retry handling and Dead Letter Topics.
- Reservation expiration and recovery workers.
- PostgreSQL and Redis inventory reconciliation.
- React management dashboard.
- Integration testing.
- Java-based concurrency benchmarking.
- Docker Compose deployment.

### Outside Current Scope

- Payment gateway integration.
- Shipping and delivery management.
- Customer authentication.
- Complete commercial checkout platform.

---

## 🔮 Future Improvements

- Performance testing at larger concurrency levels.
- Distributed tracing and centralized observability.
- Prometheus and Grafana monitoring.
- Cloud deployment.
- Fault injection and resilience testing.
- Horizontal scaling and multi-instance benchmarking.

These are planned improvements rather than currently implemented features.

---

## 👨‍💻 Author

<div align="center">

### Kush Pathak

**Computer Science & Engineering | Backend & Full-Stack Development**

Interested in backend engineering, distributed systems, and building reliable software.

[![GitHub](https://img.shields.io/badge/GitHub-kushpathakgit-181717?style=for-the-badge&logo=github)](https://github.com/kushpathakgit)

[![Portfolio](https://img.shields.io/badge/Portfolio-Visit-0A66C2?style=for-the-badge&logo=googlechrome)](https://portfolio-umber-pi-51.vercel.app/)

---

**⚡ Built with Java, Redis, Kafka & PostgreSQL**

*Engineering reliable order processing under concurrent workloads.*

</div>
