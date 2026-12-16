# PulseGuard Documentation

All architecture notes, feature specifications, roadmaps, visual guides, and codebase knowledge-graph links live here so the repository root stays minimal (`README.md`, `LICENSE`).

## Architecture & Guides (`docs/architecture/`, `docs/guide/`)

- [Illustrated Walkthrough Guide (Screenshots + Flows)](guide/pulseguard-illustrated-guide.md) — Step-by-step visual guide with live UI screenshots and architecture diagrams.
- [Research & Live Verification Lock](architecture/01-research-verification.md) — Verified library versions, cloud constraints, and free-tier setup notes.
- [Technical Architecture & Shared Catalog](architecture/02-architecture-and-contracts.md) — System architecture, component responsibilities, and shared catalog.
- [Honest Project Review & Scope Rationale](architecture/pulseguard-review.md) — Early design critique, market verification, and v1 scope focus.
- [Future Plans & Roadmap](future_plans.md) — Planned enhancements, hosting/rollout blockers, and collaborative workspace roadmap.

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

- [v2 Master Implementation Plan (Locked)](roadmap/01-v2-master-plan.md) — Wave A–D phased engineering blueprint, Autonomous vs Manual owner split, Flyway V4–V6 schemas, and verification gates.
- [v2 Execution Orchestration Prompt (Locked)](roadmap/02-execution-orchestration-prompt.md) — Ready-to-paste agent/swarm dispatch brief to execute the v2 master plan wave-by-wave (Gravitas invariants, TDD loops, LOC gate, owner split).
- [Future Plans & Raw Requirements](future_plans.md) — Captured user requirements, constraints, audit gap tracker, and blocked external items.
- [Project Constitution](../.specify/memory/constitution.md)
- [Graphify Report](../graphify-out/GRAPH_REPORT.md) & [Interactive Knowledge Graph](../graphify-out/graph.html)

## Getting Started

1. Read the main [README.md](../README.md) for project overview and quick start
2. Check the [Project Status](roadmap/progress.md) to see what's implemented
3. Review [Architecture & Research](architecture/01-research-verification.md) for tech stack details
4. Follow the implementation plan in [v2 Master Plan](roadmap/01-v2-master-plan.md)
