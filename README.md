 <div align="center">

# ⚡ ORDER ENGINE

### Distributed Order Processing & Inventory Management System

<img src="https://readme-typing-svg.demolab.com?font=Fira+Code&weight=500&size=19&duration=3000&pause=1000&color=38BDF8&center=true&vCenter=true&width=850&lines=Built+with+Java+21+%26+Spring+Boot;Redis-Powered+Inventory+Management;Event-Driven+Processing+with+Apache+Kafka;Designed+to+Prevent+Inventory+Overselling;Exploring+Real-World+Distributed+Systems" alt="Animated typing introduction" />

<br/>

<img src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" />
<img src="https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" />
<img src="https://img.shields.io/badge/PostgreSQL-17-4169E1?style=for-the-badge&logo=postgresql&logoColor=white" />
<img src="https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white" />

<img src="https://img.shields.io/badge/Apache_Kafka-4.1.1-231F20?style=for-the-badge&logo=apachekafka&logoColor=white" />
<img src="https://img.shields.io/badge/React-TypeScript-3178C6?style=for-the-badge&logo=react&logoColor=white" />
<img src="https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white" />
<img src="https://img.shields.io/badge/Maven-Build-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white" />

<br/><br/>

**A full-stack distributed system built to explore concurrency, inventory consistency, asynchronous processing, and reliable event-driven architecture.**

<br/>

[Overview](#-overview) •
[Features](#-key-features) •
[Architecture](#-system-architecture) •
[Workflow](#-order-processing-workflow) •
[Getting Started](#-getting-started)

<br/>

[![GitHub stars](https://img.shields.io/github/stars/kushpathakgit/order-engine?style=social)](https://github.com/kushpathakgit/order-engine)
[![GitHub forks](https://img.shields.io/github/forks/kushpathakgit/order-engine?style=social)](https://github.com/kushpathakgit/order-engine)
[![GitHub last commit](https://img.shields.io/github/last-commit/kushpathakgit/order-engine?color=blue)](https://github.com/kushpathakgit/order-engine/commits/main)

</div>

---

## 📌 Overview

**Order Engine** is a full-stack order processing and inventory management system designed to explore how distributed backend systems handle concurrent purchase requests without overselling available inventory.

Imagine hundreds of users trying to purchase the last few units of the same product simultaneously.

How do you ensure that:
- Inventory is never oversold?
- Multiple requests are processed safely?
- Duplicate requests do not create duplicate orders?
- Database changes and Kafka events remain consistent?
- Failed operations can be retried or recovered?

Order Engine explores these challenges using Redis, PostgreSQL, Apache Kafka, and Spring Boot.

### 🎯 Core Objectives

- Build concurrency-safe inventory reservation mechanisms.
- Implement asynchronous order processing.
- Maintain consistency across Redis and PostgreSQL.
- Handle duplicate requests and events through idempotency.
- Implement reliable event publishing using the Transactional Outbox Pattern.
- Explore failure recovery, retries, and distributed coordination.

---

## ✨ Key Features

| Feature | Implementation |
|---|---|
| ⚡ Atomic Inventory Reservation | Redis Lua Scripts |
| 🔐 Distributed Locking | Redis-based coordination |
| 🚫 Overselling Prevention | Atomic stock reservation |
| 🔁 Idempotency | Duplicate request and event protection |
| 📨 Event-Driven Architecture | Apache Kafka |
| 📦 Transactional Outbox | PostgreSQL + Kafka |
| 🔄 Failure Recovery | Compensation and reservation recovery |
| 🚨 Retry Mechanism | Kafka consumer retries |
| ☠️ Dead Letter Topic | Failed event isolation |
| ⏳ Reservation Lifecycle | Reservation creation, confirmation, release and expiration |
| 🖥️ Management Dashboard | React + TypeScript |
| 🧪 Integration Testing | Testcontainers |

---

## 🏗️ System Architecture

The application separates synchronous request acceptance from asynchronous order processing.

The API coordinates inventory reservations and persists events, while Kafka enables background processing.

### High-Level Architecture

```mermaid
flowchart TB
    U(["👤 Users"])

    FE["React + TypeScript Frontend"]
    API["Spring Boot REST API"]

    REDIS[("Redis")]
    DB[("PostgreSQL")]
    KAFKA[("Apache Kafka")]

    INV["Atomic Inventory Reservation"]
    OUT["Transactional Outbox"]
    WORKER["Order Processing Worker"]

    STATUS["Request Status Management"]
    COMP["Compensation & Recovery"]
    DLT["Dead Letter Topic"]

    U --> FE
    FE --> API

    API --> REDIS
    API --> DB

    API --> INV
    INV --> REDIS

    API --> OUT
    OUT --> DB

    DB -. "Outbox Publisher" .-> KAFKA
    KAFKA --> WORKER

    WORKER --> DB
    WORKER --> STATUS
    STATUS --> REDIS

    WORKER --> COMP
    COMP --> REDIS
    COMP --> DB

    KAFKA -. "Retries exhausted" .-> DLT

    style API fill:#14532d,color:#fff
    style REDIS fill:#991b1b,color:#fff
    style DB fill:#1d4ed8,color:#fff
    style KAFKA fill:#713f12,color:#fff
    style WORKER fill:#164e63,color:#fff
```

### Technology Stack

| Layer | Technology |
|---|---|
| Programming Language | Java 21 |
| Backend Framework | Spring Boot |
| Frontend | React, TypeScript |
| Database | PostgreSQL 17 |
| Caching & Coordination | Redis 7 |
| Message Broker | Apache Kafka 4.1.1 |
| API Communication | REST, Axios |
| Server State | TanStack React Query |
| Containerization | Docker, Docker Compose |
| Build Tool | Maven |
| Integration Testing | Testcontainers |

---

## 🔄 Order Processing Workflow

The system uses asynchronous processing to separate order request acceptance from final order creation.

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

    User->>API: Submit order request
    API->>Redis: Atomically reserve stock

    alt Insufficient inventory
        Redis-->>API: Reservation rejected
        API-->>User: Request rejected

    else Inventory available
        Redis-->>API: Reservation successful

        API->>DB: Persist outbox event
        API->>Redis: Mark request PENDING

        API-->>User: 202 Accepted + Request ID

        DB->>Kafka: Publish outbox event
        Kafka->>Worker: Consume event

        Worker->>DB: Confirm reservation and persist order
        Worker->>Redis: Mark request COMPLETED

        User->>API: Check request status
        API-->>User: COMPLETED + Order ID
    end
```

### Step-by-Step Execution

1. **Request Submission:** The client submits a product ID and requested quantity.
2. **Inventory Reservation:** Redis Lua scripts atomically check and reserve available stock.
3. **Outbox Persistence:** The application stores the order-request event in PostgreSQL.
4. **Request Acceptance:** The API returns `202 Accepted` with a request ID.
5. **Event Publishing:** The Outbox Publisher forwards pending events to Kafka.
6. **Asynchronous Processing:** A Kafka consumer processes the order request.
7. **Order Persistence:** The worker confirms the reservation and persists the order.
8. **Status Update:** The request status changes from `PENDING` to `COMPLETED`.
9. **Failure Handling:** Retry, compensation, Dead Letter Topics, and recovery mechanisms handle failures.

---

## 🧠 Engineering Concepts

This project focuses on backend engineering concepts commonly encountered in distributed systems.

| Concept | How It Is Used |
|---|---|
| Cache-Aside Pattern | Redis product caching |
| Atomic Operations | Redis Lua scripts |
| Distributed Locking | Redis-based coordination |
| Concurrency Control | Safe inventory reservation |
| Idempotency | Duplicate request and event protection |
| Event-Driven Architecture | Kafka producers and consumers |
| Transactional Outbox | Reliable database-to-Kafka event publishing |
| Eventual Consistency | Asynchronous order persistence |
| Compensation | Inventory restoration on failure |
| Retry Mechanism | Kafka consumer retries |
| Dead Letter Topic | Isolation of repeatedly failing events |
| Reservation Lifecycle | Creation, confirmation, release and expiration |
| Recovery Workers | Recovery of interrupted reservations |

### Why These Technologies?

**⚡ Redis**

Provides low-latency inventory operations. Lua scripts allow inventory checks and updates to execute atomically, helping prevent overselling during concurrent requests.

**📨 Apache Kafka**

Decouples request acceptance from downstream order processing. Background consumers process events independently of the API request lifecycle.

**🐘 PostgreSQL**

Provides durable transactional storage for products, orders, reservations, and outbox events.

**🔄 Transactional Outbox**

Stores business changes and corresponding events within the same database transaction. A separate publisher forwards pending events to Kafka.

**🔐 Idempotency**

Protects against duplicate requests and event deliveries, preventing unintended repeated business operations.

**🛡️ Compensation and Recovery**

Redis and PostgreSQL do not share a single atomic transaction. Compensation and recovery mechanisms help handle failures between these systems.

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
├── Dockerfile
├── docker-compose.yml
├── pom.xml
└── README.md
```

---

## 🚀 Getting Started

Follow these instructions to run Order Engine locally.

### Prerequisites

Make sure you have installed:

- Java 21
- Docker Desktop
- Docker Compose
- Git

PostgreSQL, Redis, and Kafka run through Docker Compose.

### 1. Clone the Repository

```bash
git clone https://github.com/kushpathakgit/order-engine.git

cd order-engine
```

### 2. Configure Environment Variables

Create a `.env` file in the project root using values matching your Docker Compose configuration.

```env
DB_USERNAME=admin
DB_PASSWORD=your_secure_password
```

Do not commit your `.env` file.

### 3. Start the Application

Build and start all services:

```bash
docker compose up -d --build
```

Check container status:

```bash
docker compose ps
```

### 4. Access the Application

| Component | Address |
|---|---|
| 🌐 Frontend | http://localhost:8081 |
| ⚙️ Backend | http://localhost:8080 |
| 🐘 PostgreSQL | localhost:5432 |
| 🔴 Redis | localhost:6379 |
| 📨 Kafka | localhost:9092 |

### 5. View Application Logs

All services:

```bash
docker compose logs -f
```

Backend only:

```bash
docker compose logs -f backend
```

### 6. Stop the Application

```bash
docker compose down
```

To remove persistent Docker volumes:

```bash
docker compose down -v
```

**Warning:** Removing volumes deletes persisted database, Redis, and Kafka data.

---

## 🧪 Testing

The project includes integration tests for validating important application workflows.

Run the complete Maven verification lifecycle:

```bash
./mvnw clean verify
```

Run tests only:

```bash
./mvnw test
```

### Example: Submit an Asynchronous Order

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

### Check Order Request Status

```bash
curl http://localhost:8080/api/orders/requests/YOUR-REQUEST-ID
```

After successful processing:

```json
{
  "requestId": "YOUR-REQUEST-ID",
  "status": "COMPLETED",
  "orderId": 33
}
```

Actual IDs and response values may differ.

---

## 📊 Design Considerations

### Preventing Inventory Overselling

Redis Lua scripts execute stock validation and reservation atomically, ensuring concurrent requests cannot independently reserve the same available units.

### Handling Duplicate Requests

Idempotency keys help identify repeated client requests. Consumer-side idempotency protects against duplicate event processing.

### Reliable Event Publishing

The Transactional Outbox Pattern avoids the dual-write problem by persisting business changes and their corresponding events in one PostgreSQL transaction.

### Handling Distributed Failures

Redis and PostgreSQL operate independently. Compensation and recovery mechanisms help restore consistency when operations fail between the two systems.

### Asynchronous Processing

Kafka allows the API to acknowledge an accepted request without waiting for the complete order-processing workflow.

---

## 🛣️ Project Scope

### Implemented

- Product management
- Inventory reservations
- Atomic stock operations
- Asynchronous order processing
- Kafka event publishing and consumption
- Idempotency and duplicate event protection
- Transactional Outbox Pattern
- Retry handling and Dead Letter Topics
- Reservation recovery and compensation
- React management interface
- Integration testing

### Outside Current Scope

- Payment gateway integration
- Shipping and delivery management
- Customer authentication
- Complete commercial checkout platform

The project primarily focuses on backend engineering challenges involving concurrency, inventory coordination, and distributed order processing.

---

## 🔮 Future Improvements

Potential areas for further development:

- Load testing under high concurrent order traffic.
- Observability using metrics and distributed tracing.
- Cloud deployment.
- Additional fault-injection and resilience testing.

These are future improvements, not claims of currently implemented functionality.

---

## 👨‍💻 Author

<div align="center">

### Kush Pathak

**Computer Science & Engineering | Backend & Full-Stack Development**

Interested in distributed systems, backend engineering, and building reliable software.

<br/>

<a href="https://github.com/kushpathakgit">
  <img src="https://img.shields.io/badge/GitHub-kushpathakgit-181717?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Profile"/>
</a>

<a href="https://portfolio-umber-pi-51.vercel.app/">
  <img src="https://img.shields.io/badge/Portfolio-Visit-0A66C2?style=for-the-badge&logo=googlechrome&logoColor=white" alt="Portfolio"/>
</a>

<br/><br/>

**If you find this project interesting, consider giving it a ⭐**

</div>

---

<div align="center">

### ⚡ Built with Java, Redis, Kafka & PostgreSQL

*Exploring the engineering behind reliable distributed systems.*

</div>
