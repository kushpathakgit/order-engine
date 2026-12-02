&#x20;\<div align="center">

# ⚡ ORDER ENGINE

### A Distributed Order Processing & Inventory Management System

\<img src="[https://readme-typing-svg.demolab.com?font=Fira+Code&weight=500&size=18&duration=3000&pause=1000&color=38BDF8&center=true&vCenter=true&width=700&lines=Built+with+Java+%26+Spring+Boot;Redis-Powered+Inventory+Management;Event-Driven+Processing+with+Apache+Kafka;Designed+to+Prevent+Inventory+Overselling](https://readme-typing-svg.demolab.com?font=Fira+Code\&weight=500\&size=18\&duration=3000\&pause=1000\&color=38BDF8\&center=true\&vCenter=true\&width=700\&lines=Built+with+Java+%26+Spring+Boot;Redis-Powered+Inventory+Management;Event-Driven+Processing+with+Apache+Kafka;Designed+to+Prevent+Inventory+Overselling)" alt="Typing SVG" />

\<br/>




\



\


\<br/>

**A full-stack distributed system exploring concurrency, inventory consistency, asynchronous processing, and reliable event-driven architecture.**

\<br/>

[Explore Features](#-key-features) · [Architecture](#-system-architecture) · [Getting Started](#-getting-started) · [Order Workflow](#-order-processing-workflow)

\</div>

---

## 📌 Overview

**Order Engine** is a full-stack order processing and inventory management system built to explore how backend systems handle concurrent purchase requests without overselling available stock.

When multiple users attempt to purchase the same product simultaneously, the system must coordinate inventory reservations, maintain consistency across services, and process orders reliably—even when individual components experience failures.

This project addresses these challenges using:

- **Spring Boot** for REST APIs and business logic.
- **Redis** for low-latency inventory operations and distributed coordination.
- **PostgreSQL** for persistent transactional data.
- **Apache Kafka** for asynchronous event-driven processing.
- **React + TypeScript** for the management interface.
- **Docker Compose** for running the complete application stack.

The primary focus is not simply creating orders, but understanding the engineering challenges behind **concurrent inventory management and reliable distributed order processing**.

## ✨ Key Features

\<table> \<tr> \<td width="50%">

### ⚡ Atomic Inventory Reservation

- Redis-based inventory operations.
- Atomic Lua scripts for stock reservation.
- Prevents concurrent requests from overselling inventory.
- Reservation tracking and expiration handling.

\</td> \<td width="50%">

### 🔐 Distributed Coordination

- Redis distributed locking.
- Idempotent reservation operations.
- Duplicate request protection.
- Safer coordination during concurrent operations.

\</td> \</tr> \<tr> \<td width="50%">

### 📬 Event-Driven Processing

- Apache Kafka event publishing and consumption.
- Asynchronous order processing.
- Transactional Outbox Pattern.
- Retry handling and Dead Letter Topics.

\</td> \<td width="50%">

### 🔄 Failure Recovery

- Reservation lifecycle management.
- Compensation when order persistence fails.
- Recovery workers for interrupted operations.
- Duplicate event protection through idempotent consumers.

\</td> \</tr> \<tr> \<td width="50%">

### 🗄️ Persistent Data Management

- PostgreSQL-backed order and product data.
- Reservation and event tracking.
- Database transactions and locking.
- Redis/PostgreSQL inventory reconciliation.

\</td> \<td width="50%">

### 🖥️ Full-Stack Interface

- React and TypeScript frontend.
- Product management.
- Reservation and order visibility.
- Inventory monitoring dashboard.
- API integration using Axios and React Query.

\</td> \</tr> \</table>

## 🏗️ System Architecture

The application uses a layered architecture with asynchronous communication between order processing components.

```mermaid
flowchart TB
    U["👤 User"] --> FE["React + TypeScript Frontend"]
    FE --> API["Spring Boot REST API"]

    API --> PG[("PostgreSQL")]
    API --> R[("Redis")]

    R --> INV["Atomic Inventory Reservation"]
    INV --> OUT["Transactional Outbox"]

    OUT --> PG
    OUT --> K["Apache Kafka"]

    K --> W["Order Request Worker"]
    W --> PG

    W --> STATUS["Order Request Status"]
    STATUS --> R

    W --> COMP["Compensation / Recovery"]
    COMP --> R
    COMP --> PG

    K -. Retry / Failure .-> DLT["Dead Letter Topic"]
```

### Technology Stack

| Layer               | Technology           | Responsibility                     |
| ------------------- | -------------------- | ---------------------------------- |
| Backend             | Java 21, Spring Boot | REST APIs and business logic       |
| Database            | PostgreSQL 17        | Persistent application data        |
| Cache               | Redis 7              | Caching and inventory coordination |
| Messaging           | Apache Kafka 4.1.1   | Asynchronous event processing      |
| Frontend            | React, TypeScript    | User interface                     |
| API Client          | Axios                | HTTP communication                 |
| Server State        | TanStack React Query | Data fetching and caching          |
| Infrastructure      | Docker Compose       | Multi-container orchestration      |
| Build               | Maven                | Dependency and build management    |
| Integration Testing | Testcontainers       | Container-backed integration tests |

## 🔄 Order Processing Workflow

The asynchronous order processing workflow is one of the core components of this project.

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
        Kafka->>Worker: Consume ORDER_REQUESTED
        Worker->>DB: Confirm reservation and persist order
        Worker->>Redis: Mark request COMPLETED
        User->>API: Poll request status
        API-->>User: COMPLETED + Order ID
    end
```

### Workflow Breakdown

1. **Order Request:** The client submits a product ID and requested quantity.
2. **Inventory Reservation:** Redis atomically checks and reserves the requested stock.
3. **Event Creation:** The application persists an order-request event through the Transactional Outbox Pattern.
4. **Asynchronous Acknowledgement:** The API responds with `202 Accepted` and a request ID.
5. **Kafka Processing:** A background worker consumes the event.
6. **Order Persistence:** The worker confirms the reservation and persists the order in PostgreSQL.
7. **Status Tracking:** The request status transitions from `PENDING` to `COMPLETED`.
8. **Failure Handling:** Retry, Dead Letter Topic, compensation, and recovery mechanisms handle processing failures.

## 🧠 Engineering Concepts Implemented

This project explores several important distributed systems concepts:

| Concept                   | Implementation                                             |
| ------------------------- | ---------------------------------------------------------- |
| Cache-Aside Pattern       | Redis caching for product data                             |
| Atomic Operations         | Redis Lua scripts                                          |
| Distributed Locking       | Redis-based coordination                                   |
| Idempotency               | Duplicate request and event protection                     |
| Event-Driven Architecture | Kafka producers and consumers                              |
| Transactional Outbox      | Reliable database-to-Kafka event publishing                |
| Eventual Consistency      | Asynchronous order persistence                             |
| Compensation              | Restore inventory when processing fails                    |
| Retry Mechanism           | Kafka consumer retry handling                              |
| Dead Letter Queue         | Failed event isolation                                     |
| Reservation Lifecycle     | Reservation creation, confirmation, release and expiration |
| Recovery Workers          | Handling interrupted reservation workflows                 |
| Integration Testing       | Testcontainers                                             |

## 📂 Project Structure

```text
order-engine/
│
├── src/
│   ├── main/
│   │   ├── java/com/orderengine/
│   │   │   ├── config/          # Application configurations
│   │   │   ├── controller/      # REST API controllers
│   │   │   ├── dto/             # Request and response objects
│   │   │   ├── entity/          # JPA entities
│   │   │   ├── repository/      # Data access layer
│   │   │   ├── service/         # Business logic
│   │   │   └── ...              # Supporting components
│   │   │
│   │   └── resources/           # Application configuration
│   │
│   └── test/                    # Unit and integration tests
│
├── frontend/
│   ├── src/
│   │   ├── api/                 # API clients
│   │   ├── components/          # Reusable UI components
│   │   ├── pages/               # Application pages
│   │   └── types/               # TypeScript types
│   ├── Dockerfile
│   └── ...
│
├── Dockerfile
├── docker-compose.yml
├── pom.xml
└── README.md
```

## 🚀 Getting Started

### Prerequisites

Install the following:

- Java 21
- Docker Desktop
- Docker Compose
- Git

You do not need to install PostgreSQL, Redis, or Kafka separately. Docker Compose starts these services.

### 1. Clone the Repository

```bash
git clone https://github.com/kushpathakgit/order-engine.git

cd order-engine
```

### 2. Configure Environment Variables

Create a `.env` file in the project root:

```env
DB_USERNAME=admin
DB_PASSWORD=your_secure_password
```

Use your own secure password. Do not commit `.env` to GitHub.

### 3. Start the Application

Build and start all services:

```bash
docker compose up -d --build
```

Check the running containers:

```bash
docker compose ps
```

### 4. Access the Application

Once the containers are healthy, open:

| Component      | URL                                            |
| -------------- | ---------------------------------------------- |
| 🌐 Frontend    | [http://localhost:8081](http://localhost:8081) |
| ⚙️ Backend API | [http://localhost:8080](http://localhost:8080) |
| 🐘 PostgreSQL  | localhost:5432                                 |
| 🔴 Redis       | localhost:6379                                 |
| 📨 Kafka       | localhost:9092                                 |

The frontend is served through an Nginx reverse proxy, while the backend communicates with PostgreSQL, Redis, and Kafka through the Docker network.

### 5. View Application Logs

```bash
# All services
docker compose logs -f

# Backend
docker compose logs -f backend

# Kafka
docker compose logs -f kafka

# Redis
docker compose logs -f redis
```

### 6. Stop the Application

```bash
docker compose down
```

To remove persistent database, Redis, and Kafka volumes as well:

```bash
docker compose down -v
```

**Warning:** The second command permanently removes the stored Docker volume data.

## 🧪 Testing

The backend includes unit and integration testing, including Testcontainers-based tests.

Run the complete Maven verification lifecycle:

```bash
./mvnw clean verify
```

To run tests only:

```bash
./mvnw test
```

### Example: Verify an Asynchronous Order

Submit an order request:

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-order-001" \
  -d '{
    "productId": 13,
    "quantity": 1
  }'
```

The API responds with a request ID:

```json
{
  "requestId": "YOUR-REQUEST-ID",
  "status": "PENDING",
  "orderId": null
}
```

Check the request status:

```bash
curl http://localhost:8080/api/orders/requests/YOUR-REQUEST-ID
```

After successful background processing:

```json
{
  "requestId": "YOUR-REQUEST-ID",
  "status": "COMPLETED",
  "orderId": 33
}
```

The actual request ID and order ID will differ.

## 📊 Design Considerations

### Why Redis for Inventory?

A traditional database-only approach can become a bottleneck when many users compete for the same inventory.

Redis provides low-latency operations, while Lua scripts allow inventory checks and updates to execute atomically.

### Why Kafka?

Order creation does not need to wait for every downstream processing operation to finish.

Kafka allows the application to acknowledge requests quickly and process order events asynchronously.

### Why Transactional Outbox?

Writing to PostgreSQL and publishing to Kafka are two separate operations. A failure between them can leave database state and published events inconsistent.

The Outbox Pattern stores the event in the same database transaction as the associated business operation. A separate publisher then forwards pending events to Kafka.

### Why Idempotency?

Distributed systems may retry requests or deliver events more than once.

Idempotency ensures that duplicate processing does not unintentionally create multiple orders or reserve inventory repeatedly.

### Why Compensation and Recovery?

Redis and PostgreSQL do not share a single distributed transaction in this architecture.

If one stage succeeds and another fails, compensation and recovery mechanisms help restore a consistent business state.

## 🛠️ Current Project Scope

**Implemented:** Product management, inventory reservations, order processing, asynchronous Kafka workflows, retry handling, recovery, and a React management interface.

**Not included:** Payment gateway integration, shipping and delivery management, customer authentication, and a complete commercial checkout platform.

This project focuses on the backend engineering challenges of inventory coordination and distributed order processing rather than building a complete e-commerce business.

## 🔮 Future Scope

Potential directions for further exploration:

- Load testing under high concurrent order traffic.
- Observability with metrics and distributed tracing.
- Deployment to a cloud environment.
- Additional resilience and fault-injection testing.

These are future possibilities, not claims about currently implemented functionality.

## 👨‍💻 Author

\<div align="center">

### Kush Pathak

**Computer Science & Engineering | Backend & Full-Stack Development**

Interested in distributed systems, backend engineering, and building reliable software.

\


\<br/>

**If you find this project interesting, consider giving it a ⭐**

\</div>

---

\<div align="center">

\<sub>Built with ☕ Java, ⚡ Redis, 📨 Kafka, and a focus on reliable distributed systems.\</sub>

\</div>
