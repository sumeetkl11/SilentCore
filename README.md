# PulseGuard

> **The API & website monitor that catches `200 OK` lies and keeps free-tier deployments warm.**

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Tech Stack](https://img.shields.io/badge/Java-21%20LTS-blue) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-green) ![React 19](https://img.shields.io/badge/React-19.3-informational) ![TypeScript](https://img.shields.io/badge/TypeScript-7.0-blue)](https://github.com/sumeetkl11/pulseguard)

PulseGuard is a full-stack API uptime, **Silent Failure / Schema Drift Detection**, and **10-Minute Keep-Alive** monitoring platform built with **Java 21 + Spring Boot 4.2** and **React 19 + TypeScript 7**.

---

## 🎯 Core Capabilities

- **Zero-Config Silent Failure Detection:** Learns a value-free JSON structural AST over `5` consecutive `2xx` responses. Detects when APIs silently return wrong data types or missing fields.

- **Schema Drift Detection:** Uses `pgvector` embeddings to compare API responses over time and detect breaking changes before they affect users.

- **10-Minute Keep-Alive Preset:** Built-in `KEEP_ALIVE_10M` preset for keeping personal free-tier web deployments (Vercel, Render, Railway) from sleeping.

- **Security by Design:** SSRF Guard, AES-256-GCM encrypted custom headers, stateless JWT + rotating refresh tokens, zero PII storage.

- **Low-Noise Alerting:** Resend emails + webhook alerts with Redis cooldown locks and Resilience4j circuit breakers.

- **Chaos Simulator:** Built-in controllable API for testing and demonstrating outage scenarios.

- **Optional AI Assistant:** Ground up explanations using Google Gemini, grounded on your own incident history.

---

## 🏗️ Architecture

```mermaid
flowchart TD
    UI["React 19 + Vite 8 + Tailwind 4 + TanStack Query + Zustand"] --> API["Spring Boot 4.2 (Java 21 Virtual Threads)"]
    API --> PG[("Neon PostgreSQL + pgvector")]
    API --> Redis[("Upstash Redis (TLS rediss://)")]
    API --> Kafka["Aiven Apache Kafka (SASL_SSL)"]
    Kafka --> Consumers["State Machine · Drift Classifier · Rollups · Alerts · Optional Gemini AI"]
    Consumers --> Resend["Resend Email / Webhooks"]
    Consumers --> Gemini["Google Gemini API"]
    API -->|OTLP Push| Grafana["Grafana Cloud Free"]
```

---

## 🚀 Quick Start

### Prerequisites

- Java 21 LTS
- Node.js 18+
- Docker (for Kafka, Redis, etc.)

### Local Development

```bash
# Clone the repository
git clone https://github.com/sumeetkl11/pulseguard.git
cd pulseguard

# Backend (Java + Spring Boot)
cd backend
./mvnw.cmd spring-boot:run  # Windows
# or
./mvnw spring-boot:run      # Unix/Mac

# Frontend (React + Vite)
cd ../frontend
npm install
npm run dev
```

The frontend dev server runs at `http://localhost:5173` and proxies `/api` requests to `http://localhost:8080`.

### Full Stack with Docker

```bash
# Start database, Kafka, and Redis
docker compose up -d
./mvnw.cmd spring-boot:run
cd ../frontend && npm run dev
```

---

## 📖 Documentation

- **[Architecture & Research](docs/architecture/01-research-verification.md)** - Technology stack and constraints
- **[Feature Specification](docs/specs/001-silent-failure-monitor/spec.md)** - Detailed feature requirements  
- **[Implementation Plan](docs/specs/001-silent-failure-monitor/plan.md)** - Development roadmap
- **[Master Roadmap](docs/roadmap/01-v2-master-plan.md)** - v2 implementation plan (Wave A-D)

---

## 🌐 Live Demo

- **Frontend:** https://silentcore-ops.vercel.app
- **Backend:** https://pulseguard-api-5bv1.onrender.com (Render)

---

## 🛠️ Tech Stack

| Layer | Technology |
|-------|------------|
| **Backend** | Java 21 LTS, Spring Boot 4.2.0, Spring Security 7.2, Hibernate 7.4, Flyway |
| **Frontend** | React 19.3, Vite 8.4, TypeScript 7.0, Tailwind CSS 4.3, React Router 8.5 |
| **Database** | Neon PostgreSQL (Free Tier), pgvector |
| **Cache** | Upstash Redis (Free Tier) |
| **Messaging** | Aiven Apache Kafka (Free Tier) |
| **Email** | Resend Java SDK 4.33 |
| **AI** | Google GenAI Java SDK 2.6 |

---

## 🧪 Testing

```bash
# Backend tests (135 tests)
cd backend
./mvnw.cmd -B test

# Frontend type checking & build
cd ../frontend
npm run typecheck
npm run build
```

---

## 🤝 Contributing

Please read the [Contributing Guide](CONTRIBUTING.md) for development setup and pull request process.

---

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

---

## 🙏 Acknowledgments

Built with ❤️ for developers who need reliable monitoring on free tiers. Special thanks to the open-source community for Neon, Upstash, Aiven, and Resend for their generous free tiers.