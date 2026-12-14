# PulseGuard Documentation

All architecture notes, feature specifications, and codebase knowledge-graph links live here so the repository root stays minimal (`README.md`, `LICENSE`, `future_plans.md`).

## Architecture (`docs/architecture/`)

- [Research & Live Verification Lock](architecture/01-research-verification.md) — Verified library versions, cloud constraints, and free-tier setup notes.
- [Technical Architecture & Shared Catalog](architecture/02-architecture-and-contracts.md) — System architecture, component responsibilities, and shared catalog.

## Feature Specifications (`docs/specs/`)

### `001-silent-failure-monitor`

- [Feature Specification](specs/001-silent-failure-monitor/spec.md)
- [Implementation Plan](specs/001-silent-failure-monitor/plan.md)
- [Canonical Data Model](specs/001-silent-failure-monitor/data-model.md)
- [Research Notes](specs/001-silent-failure-monitor/research.md)
- [REST & Kafka Event Contracts](specs/001-silent-failure-monitor/contracts/rest-and-events.md)
- [Swarm-Ready Task Graph](specs/001-silent-failure-monitor/tasks.md)
- [Quickstart & Validation Guide](specs/001-silent-failure-monitor/quickstart.md)
- Checklists:
  - [Architecture, Security & Quality Checklist](specs/001-silent-failure-monitor/checklists/architecture-security-quality.md)
  - [Requirements Checklist](specs/001-silent-failure-monitor/checklists/requirements.md)

## Roadmap, Governance & Codebase Graph

- [Future Plans & Roadmap](../future_plans.md)
- [Project Constitution](../.specify/memory/constitution.md)
- [Graphify Report](../graphify-out/GRAPH_REPORT.md) & [Interactive Knowledge Graph](../graphify-out/graph.html)
