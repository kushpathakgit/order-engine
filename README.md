&#x20;\<div align="center">

# ⚡ ORDER ENGINE

### Distributed Order Processing & Inventory Management System

\<img src="[https://readme-typing-svg.demolab.com?font=Fira+Code&weight=500&size=18&duration=3000&pause=1000&color=38BDF8&center=true&vCenter=true&width=700&lines=Built+with+Java+%26+Spring+Boot;Redis-Powered+Inventory+Management;Event-Driven+Processing+with+Apache+Kafka;Designed+to+Prevent+Inventory+Overselling](https://readme-typing-svg.demolab.com?font=Fira+Code\&weight=500\&size=18\&duration=3000\&pause=1000\&color=38BDF8\&center=true\&vCenter=true\&width=700\&lines=Built+with+Java+%26+Spring+Boot;Redis-Powered+Inventory+Management;Event-Driven+Processing+with+Apache+Kafka;Designed+to+Prevent+Inventory+Overselling)" alt="Typing SVG" />

\<br/>

\<img src="[https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge\&logo=openjdk\&logoColor=white)" /> \<img src="[https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=for-the-badge&logo=springboot&logoColor=white](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=for-the-badge\&logo=springboot\&logoColor=white)" /> \<img src="[https://img.shields.io/badge/PostgreSQL-17-4169E1?style=for-the-badge&logo=postgresql&logoColor=white](https://img.shields.io/badge/PostgreSQL-17-4169E1?style=for-the-badge\&logo=postgresql\&logoColor=white)" /> \<img src="[https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white](https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge\&logo=redis\&logoColor=white)" /> \<img src="[https://img.shields.io/badge/Apache_Kafka-4.1.1-231F20?style=for-the-badge&logo=apachekafka&logoColor=white](https://img.shields.io/badge/Apache_Kafka-4.1.1-231F20?style=for-the-badge\&logo=apachekafka\&logoColor=white)" /> \<img src="[https://img.shields.io/badge/React-TypeScript-61DAFB?style=for-the-badge&logo=react&logoColor=black](https://img.shields.io/badge/React-TypeScript-61DAFB?style=for-the-badge\&logo=react\&logoColor=black)" /> \<img src="[https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge\&logo=docker\&logoColor=white)" />

\<br/>\<br/>

**A full-stack distributed system exploring concurrency, inventory consistency, asynchronous processing, and reliable event-driven architecture.**

\<br/>

[Features](#-key-features) · [Architecture](#-system-architecture) · [Getting Started](#-getting-started) · [Workflow](#-order-processing-workflow)

\</div>

---

## 📌 Overview

Order Engine is a full-stack order processing and inventory management system built to explore how backend systems handle concurrent purchase requests without overselling available stock.

When multiple users attempt to purchase the same product simultaneously, the system coordinates inventory reservations, maintains consistency across services, and processes orders asynchronously.

**Core technologies:**

- Java 21 and Spring Boot for REST APIs and business logic.
- Redis for caching, atomic inventory operations, and distributed coordination.
- PostgreSQL for persistent transactional data.
- Apache Kafka for asynchronous event processing.
- React and TypeScript for the management interface.
- Docker Compose for running the complete application stack.

## ✨ Key Features

| Feature                    | Description                                      |
| -------------------------- | ------------------------------------------------ |
| ⚡ Atomic Inventory         | Redis Lua scripts for atomic stock reservation   |
| 🔐 Distributed Locking     | Redis-based coordination                         |
| 🔁 Idempotency             | Protection against duplicate requests and events |
| 📨 Event-Driven Processing | Kafka producers and consumers                    |
| 📦 Transactional Outbox    | Reliable database-to-Kafka event publishing      |
| 🔄 Failure Recovery        | Compensation and reservation recovery            |
| 🚨 Retry & DLT             | Kafka retry handling and Dead Letter Topics      |
| 🖥️ React Dashboard        | Product, order and inventory management          |
| 🧪 Integration Testing     | Testcontainers-based tests                       |

## 🏗️ System Architecture

```mermaid
flowchart TB
    U["User"] --> FE["React + TypeScript Frontend"]
    FE --> API["Spring Boot REST API"]

    API --> R[("Redis")]
    API --> PG[("PostgreSQL")]

    R --> INV["Atomic Inventory Reservation"]
    INV --> OUT["Transactional Outbox"]

    OUT --> PG
    OUT --> K["Apache Kafka"]

    K --> W["Order Request Worker"]
    W --> PG
    W --> STATUS["Request Status"]
    STATUS --> R

    W --> COMP["Compensation and Recovery"]
    COMP --> R
    COMP --> PG

    K -. Retry / Failure .-> DLT["Dead Letter Topic"]
```

### Technology Stack

| Layer               | Technology           |
| ------------------- | -------------------- |
| Backend             | Java 21, Spring Boot |
| Database            | PostgreSQL 17        |
| Cache               | Redis 7              |
| Messaging           | Apache Kafka 4.1.1   |
| Frontend            | React, TypeScript    |
| API Client          | Axios                |
| Server State        | TanStack React Query |
| Infrastructure      | Docker Compose       |
| Build               | Maven                |
| Integration Testing | Testcontainers       |

## 🔄 Order Processing Workflow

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

        User->>API: Poll request status
        API-->>User: COMPLETED + Order ID
    end
```

### Workflow

1. Client submits a product ID and requested quantity.
2. Redis atomically checks and reserves available stock.
3. The application persists an order-request event using the Transactional Outbox Pattern.
4. The API returns `202 Accepted` with a request ID.
5. Kafka delivers the event to a background worker.
6. The worker confirms the reservation and persists the order in PostgreSQL.
7. The request status transitions from `PENDING` to `COMPLETED`.
8. Retry, compensation, Dead Letter Topic, and recovery mechanisms handle failures.

## 🧠 Engineering Concepts

| Concept                   | Application                                    |
| ------------------------- | ---------------------------------------------- |
| Cache-Aside Pattern       | Redis product caching                          |
| Atomic Operations         | Redis Lua scripts                              |
| Distributed Locking       | Redis coordination                             |
| Idempotency               | Duplicate request and event protection         |
| Event-Driven Architecture | Kafka producers and consumers                  |
| Transactional Outbox      | Reliable event publishing                      |
| Eventual Consistency      | Asynchronous order persistence                 |
| Compensation              | Inventory restoration on failure               |
| Retry Mechanism           | Kafka consumer retries                         |
| Dead Letter Topic         | Failed event isolation                         |
| Reservation Lifecycle     | Creation, confirmation, release and expiration |
| Recovery Workers          | Interrupted reservation recovery               |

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
│   │   └── resources/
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

## 🚀 Getting Started

### Prerequisites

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

Create a `.env` file in the project root, using values matching your Docker Compose configuration:

```env
DB_USERNAME=admin
DB_PASSWORD=your_secure_password
```

Do not commit your `.env` file.

### 3. Start the Application

```bash
docker compose up -d --build
```

Check container status:

```bash
docker compose ps
```

### 4. Access the Application

| Component     | Address                                        |
| ------------- | ---------------------------------------------- |
| 🌐 Frontend   | [http://localhost:8081](http://localhost:8081) |
| ⚙️ Backend    | [http://localhost:8080](http://localhost:8080) |
| 🐘 PostgreSQL | localhost:5432                                 |
| 🔴 Redis      | localhost:6379                                 |
| 📨 Kafka      | localhost:9092                                 |

### 5. View Logs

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

To remove persistent Docker volumes too:

```bash
docker compose down -v
```

**Warning:** This removes stored database, Redis, and Kafka volume data.

## 🧪 Testing

Run the Maven verification lifecycle:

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

Check request status:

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

Actual IDs will differ.

## 📊 Design Considerations

**Why Redis?**

Redis provides low-latency inventory operations. Lua scripts allow stock checks and updates to execute atomically, helping prevent concurrent requests from overselling inventory.

**Why Kafka?**

Kafka decouples request acceptance from downstream order processing, allowing the API to respond quickly while background consumers handle persistence.

**Why Transactional Outbox?**

The Outbox Pattern stores business changes and their corresponding events in the same database transaction. A separate publisher forwards pending events to Kafka.

**Why Idempotency?**

Requests and events may be retried or delivered more than once. Idempotency prevents duplicate processing from creating unintended business operations.

**Why Compensation and Recovery?**

Redis and PostgreSQL do not share a single atomic transaction. Compensation and recovery mechanisms help handle failures between the two systems.

## 🛠️ Project Scope

**Implemented:** Product management, inventory reservations, order processing, asynchronous Kafka workflows, retry handling, recovery, and a React management interface.

**Not included:** Payment gateway integration, shipping and delivery management, customer authentication, or a complete commercial checkout platform.

The project focuses on backend engineering challenges in concurrency, inventory coordination, and distributed order processing.

## 🔮 Future Scope

- Load testing under high concurrent order traffic.
- Observability with metrics and distributed tracing.
- Cloud deployment.
- Additional fault-injection and resilience testing.

These are potential future improvements, not currently implemented features.

## 👨‍💻 Author

\<div align="center">

### Kush Pathak

**Computer Science & Engineering | Backend & Full-Stack Development**

Interested in distributed systems, backend engineering, and building reliable software.

\<a href="[https://github.com/kushpathakgit](https://github.com/kushpathakgit)">
&#x20; \<img src="[https://img.shields.io/badge/GitHub-kushpathakgit-181717?style=for-the-badge&logo=github](https://img.shields.io/badge/GitHub-kushpathakgit-181717?style=for-the-badge\&logo=github)" />
\</a>
\<a href="[https://portfolio-umber-pi-51.vercel.app/](https://portfolio-umber-pi-51.vercel.app/)">
&#x20; \<img src="[https://img.shields.io/badge/Portfolio-Visit-0A66C2?style=for-the-badge&logo=googlechrome&logoColor=white](https://img.shields.io/badge/Portfolio-Visit-0A66C2?style=for-the-badge\&logo=googlechrome\&logoColor=white)" />
\</a>

\<br/>\<br/>

**If you find this project interesting, consider giving it a ⭐**

\</div>

---

\<div align="center">
\<sub>Built with ☕ Java, ⚡ Redis, 📨 Kafka, and a focus on reliable distributed systems.\</sub>
\</div>
