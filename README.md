# Global Rate Limiter as a Service
A high-performance, distributed rate limiting system built with **Spring Boot**, **Redis**, **Kafka**, and **PostgreSQL**. The solution is designed for horizontally scalable deployments where multiple application instances share rate-limiting state while keeping the request path fast and resilient.

---

# Table of Contents

* Overview
* Architecture
* Technology Stack
* Project Structure
* Design Decisions
* Prerequisites
* Running the Application
* Docker Services
* API Documentation
* Running Tests
* Integration Testing
* Verifying Edge Cases
* Failure Scenarios
* Assumptions
* Future Improvements

---

# Overview

The system provides:

* Distributed rate limiting using Redis.
* Configurable quotas per client.
* fixed window enforcement using Redis Lua scripts. Boundary burst up to 2× quota.
* Asynchronous analytics processing using Kafka.
* PostgreSQL persistence.
* Local fallback rate limiting using Caffeine when Redis becomes unavailable.
* Circuit Breaker protection using Resilience4j.
* Dockerized deployment.
* Integration testing with Testcontainers.

The project intentionally separates analytics processing from the rate limiter so that analytics never slows down the critical request path.

---

# Architecture

```text
                        +----------------------+
                        |   External Clients   |
                        +----------+-----------+
                                   |
                                   |
                                   v
                   +-------------------------------+
                   |      Rate Limiter Service     |
                   +-------------------------------+
                     |            |            |
                     |            |            |
                     |            |            |
                 PostgreSQL     Redis       Kafka
            (Client Config)  (Counters)      |
                                              |
                                              |
                                              v
                              +-----------------------------+
                              |     Analytics Service       |
                              +-----------------------------+
                                            |
                                            |
                                            v
                                      PostgreSQL
```

---

# Technology Stack

| Technology        | Purpose                          |
| ----------------- | -------------------------------- |
| Java 21           | Programming language             |
| Spring Boot 3.5.4 | Application framework            |
| Spring Data JPA   | Persistence                      |
| PostgreSQL        | Client configuration & analytics |
| Redis             | Distributed counters             |
| Redis Lua Script  | Atomic rate limiting             |
| Apache Kafka      | Event streaming                  |
| Resilience4j      | Circuit breaker                  |
| Caffeine          | Fallback rate limiter            |
| Docker            | Containerization                 |
| Docker Compose    | Local orchestration              |
| Testcontainers    | Integration testing              |
| Gradle            | Build tool                       |
| JUnit 5           | Testing                          |
| Mockito           | Unit testing                     |

---

# Project Structure

```text
distributed-rate-limiter
│
├── core
│   ├── dto
│   ├── shared
│   ├── events
│   └── utilities
│
├── rate-limiter-service
│   ├── controller
│   ├── service
│   ├── repository
│   ├── redis
│   ├── kafka
│   └── configuration
│
├── analytics-service
│   ├── controller
│   ├── service
│   ├── repository
│   └── kafka
│
├── env
│   ├── rate-limiter-service.env
│   └── analytics-service.env
│
├── docker-compose.yml
│
└── README.md
```

---

# Design Decisions

## Why Redis?

Redis provides a shared distributed counter across multiple application instances. A Redis Lua script guarantees atomic updates, preventing race conditions under concurrent load.

---

## Why Kafka?

Analytics logging is intentionally asynchronous. Every approved request publishes an event to Kafka, allowing analytics and billing to be processed independently without increasing request latency.

---

## Why PostgreSQL?

PostgreSQL stores:

* Client configuration
* Analytics records
* Historical usage information

---

## Why Caffeine?

During Redis outages, a lightweight in-memory rate limiter temporarily protects downstream systems while prioritizing service availability.

---

## Why Circuit Breaker?

Repeated Redis failures open the circuit breaker, preventing unnecessary network calls and immediately switching traffic to the fallback implementation.

---

# Prerequisites

Install the following before running the project.

* Java 21
* Docker Desktop (or Docker Engine)
* Docker Compose
* Gradle 8+

---

# Running the Application

## Unzip the file

```
BenjaminEdet_Global_Rate_Limiter_as_a_Service.zip
```
---

## Build Docker images

```bash
docker compose build
```

---

## Start the environment

```bash
docker compose up
```

or

```bash
docker compose up -d
```

---

## Stop the environment

```bash
docker compose down
```

To remove persisted Docker volumes:

```bash
docker compose down -v
```

---

# Docker Services

The Docker Compose file provisions the following services.

| Service                | Description                   | Port |
|------------------------|-------------------------------|------|
| Rate Limiter Service 1 | Main REST API                 | 8080 |
| Rate Limiter Service 2 | Main REST API                 | 8081 |
| Analytics Service      | Analytics REST API            | 8081 |
| PostgreSQL             | Primary database              | 5433 |
| Redis                  | Distributed counter store     | 6379 |
| Kafka                  | Event broker                  | 9091 |
| pgAdmin                | PostgreSQL UI                 | 8083 |
| Nginx                  | Reverse Proxy / Load Balancer | 9091 |

---

# Docker Networks

The environment is divided into three logical networks.

| Network  | Purpose                           |
| -------- | --------------------------------- |
| backend  | Application ↔ Redis communication |
| database | PostgreSQL communication          |
| kafka    | Kafka messaging                   |

---

# Docker Volumes

Persistent Docker volumes.

| Volume   | Purpose               |
| -------- | --------------------- |
| postgres | PostgreSQL data       |
| pgadmin  | pgAdmin configuration |

Kafka data is mounted using:

```text
../kafka-volumes/server-1
```

---

# Verify Containers

After startup,

```bash
docker compose ps
```

Expected containers:

```text
rate-limiter-service
analytics-service
postgres-sql-rtl
redis-rtl
kafka-rtl-1
pgadmin-rtl
```

---

# Accessing Services

## Rate Limiter

```
http://localhost:8080
http://localhost:8081
```

---

## Analytics

```
http://localhost:8081
```

---

## Nginx (load balancer routes)

```
/rate-limiter/
/analytics/
```

---

## PostgreSQL

```
Host: localhost

Port: 5433

Database: global_rate_limiter

Username: user

Password: password
```

---

## Redis

```
localhost:6379
```

---

## Kafka

External listener

```
localhost:9091
```

Internal Docker listener

```
kafka:9192
```

---

## pgAdmin

```
http://localhost
```

Login

```
Email:
user@domain.com

Password:
SuperSecret
```

---

# REST APIs

---

## Create Client

**POST**

```
/clients
```

Request

```json
{
    "name":"Premium Client",
    "quota":100,
    "windowSeconds":60
}
```

Response

```json
{
    "id":"<generated-id>",
    "name":"Premium Client",
    "quota":100,
    "windowSeconds":60
}
```

---

## Check Rate Limit

**POST**

```
/rate-limit/check
```

Request

```json
{
    "clientId":"<client-id>"
}
```

Successful response

```json
{
    "allowed":true,
    "remaining":99,
    "windowSeconds":60
}
```

Rejected response

```json
{
    "allowed":false,
    "remaining":0,
    "windowSeconds":60
}
```

---

## Client Analytics

**GET**

```
/analytics/client/{clientId}
```

Example response

```json
{
    "clientId":"<client-id>",
    "totalRequests":250,
    "averageLatency":12.4,
    "requestsToday":24
}
```

---

## Trend Endpoint

**GET**

```
/analytics/trend/{clientId}?days=30
```

Example

```json
[
  {
    "date":"2026-07-20",
    "requests":42
  }
]
```

---

# Running Unit Tests

Execute all unit tests.

```bash
./gradlew test
```

---

# Running Integration Tests

Integration tests use Testcontainers.

The following containers are started automatically during test execution.

* PostgreSQL
* Redis
* Kafka

Run

```bash
./gradlew test
```

No local installations of PostgreSQL, Kafka, or Redis are required for the integration tests.

---

# Code Coverage

Generate a JaCoCo report.

```bash
./gradlew jacocoTestReport
```

Coverage report

```text
rate-limiter-service/build/reports/jacoco/test/html/index.html

analytics-service/build/reports/jacoco/test/html/index.html
```

---

# Verifying Edge Cases

## 1. Quota Enforcement

Create a client with:

```
Quota = 100

Window = 60 seconds
```

Execute 101 requests.

Expected result

* Requests 1–100 are approved.
* Request 101 is rejected.

---

## 2. Window Reset

Create

```
Quota = 2

Window = 5 seconds
```

Steps

1. Send two requests.
2. Third request is rejected.
3. Wait five seconds.
4. Send another request.

Expected

The new request should be accepted because the rate-limiting window has expired.

---

## 3. Concurrent Requests

Generate hundreds of concurrent requests for the same client.

Expected

* Exactly the configured quota is approved.
* Remaining requests are rejected.

This validates the atomic Redis Lua implementation.

---

## 4. Redis Cache

Invoke the same client repeatedly.

Expected

The first request loads the client configuration from PostgreSQL.

Subsequent requests use the cached Redis configuration until the cache expires.

---

## 5. Analytics

Generate several successful requests.

Call

```
GET /analytics/client/{clientId}
```

Verify

* Total requests increase.
* Average latency is calculated.
* Today's request count is updated.

---

# Failure Scenarios

## Redis Failure

Stop Redis.

```bash
docker stop redis-rtl
```

Expected

* Circuit Breaker opens.
* Requests are handled by the Caffeine fallback.
* Service remains available.

---

## Kafka Failure

Stop Kafka.

```bash
docker stop kafka-rtl-1
```

Expected

* Rate limiting continues.
* Analytics events cannot be published.
* Request latency remains unaffected.

---

## PostgreSQL Failure

Stop PostgreSQL.

```bash
docker stop postgres-sql-rtl
```

Expected

* Cached client configurations continue to work until they expire.
* Uncached clients cannot be resolved.
* Analytics persistence becomes unavailable.

---

# Assumptions

* Redis is the source of truth for distributed request counters.
* Analytics processing is eventually consistent.
* Client configuration changes are infrequent and can be safely cached.
* Every successful request is published asynchronously to Kafka.
* Docker Compose is used for local development.
* Fallback behaviour:- local quota = `quota / 2` per instance

---

# Future Improvements

* Prometheus metrics
* Grafana dashboards
* OpenTelemetry tracing
* Kafka Dead Letter Queue (DLQ)
* Retry policies for Kafka producers
* Authentication and authorization
* Kubernetes manifests
* Redis Cluster support
* Horizontal Pod Autoscaler
* Distributed configuration using Spring Cloud Config

---

# Author

This project was developed as a solution to a distributed systems coding assessment demonstrating the implementation of a scalable rate-limiting platform using Spring Boot, Redis, Kafka, PostgreSQL, Docker, and Testcontainers.
