# Architecture, Security & Quota Requirements Checklist: PulseGuard

**Purpose**: Reviewer-owned "Unit Tests for Requirements" validating requirement completeness, clarity, consistency, security coverage, free-tier quota safeguards, and modularity rules across `spec.md`, `plan.md`, `data-model.md`, and `tasks.md` prior to coding.
**Created**: 2026-12-12
**Feature**: [spec.md](../spec.md) · [plan.md](../plan.md) · [data-model.md](../data-model.md)

**Note**: This custom checklist is generated following `/speckit-checklist` rules based on feature context and locked research constraints (`docs/01-research-verification.md`).
**Review Ownership**: This checklist is a reviewer-owned requirements-quality review artifact. Mark an item `[x]` only when the reviewer determines the requirements-quality criterion is satisfied.
**Marker Semantics**: `[x]` means the criterion has been reviewed and satisfied for requirements quality. It does not mean implementation work is complete.

## Requirement Completeness

- [ ] CHK001 Are all four monitor health lifecycle states (`UP`, `DEGRADED`, `CONFIRMED_DOWN`, `RECOVERED`) and their exact entry/exit triggers specified? [Completeness, Spec §FR-006, Data-Model §3.1]
- [ ] CHK002 Are the exact baseline learning sample threshold (`5` consecutive `2xx` JSON responses) and baseline activation conditions defined? [Completeness, Spec §FR-007, Data-Model §2.6]
- [ ] CHK003 Are both standard monitoring intervals (`30s..86400s`) and the 10-Minute Keep-Alive preset (`600s`) explicitly documented in monitor creation requirements? [Completeness, Spec §FR-002, Data-Model §2.4]
- [ ] CHK004 Are personal email notification requirements, webhook notification requirements, and recovery notification triggers all explicitly specified? [Completeness, Spec §FR-010]
- [ ] CHK005 Are requirements defined for all six fault-injection modes of the built-in Chaos Simulator (`HEALTHY_JSON`, `HTTP_500`, `LATENCY_3S`, `SCHEMA_BREAK_MISSING_FIELD`, `SCHEMA_BREAK_TYPE_FLIP`, `NON_JSON_HTML`)? [Completeness, Spec §FR-012, Data-Model §2.8]

## Requirement Clarity & Measurability

- [ ] CHK006 Are the exact structural conditions distinguishing `NONE`, `INFO`, `WARNING`, and `BREAKING` schema drift unambiguously defined? [Clarity, Spec §FR-008, Data-Model §3.2]
- [ ] CHK007 Is "alert spam prevention" quantified with an explicit default cooldown window (`15` minutes) and configurable bounds (`5..1440` minutes)? [Clarity, Spec §FR-011, Data-Model §2.8]
- [ ] CHK008 Are TLS certificate expiry warning thresholds quantified in days (`<= 14` days remaining)? [Clarity, Spec §FR-010, Spec §US1]
- [ ] CHK009 Are raw check retention duration (`48` hours) and rollup aggregation granularity (hourly) explicitly quantified? [Measurability, Spec §FR-014, Data-Model §2.5]
- [ ] CHK010 Are file modularity constraints quantified with objective line-of-code thresholds (`<= 200` target, `250` hard ceiling)? [Measurability, Constitution §I, Plan §Global Constraints]

## Security & Privacy Boundaries

- [ ] CHK011 Does the specification explicitly define every blocked network range (loopback, private networks, link-local/cloud metadata, IPv6 equivalents, unsafe redirects) for SSRF protection at both registration and DNS-resolution time? [Coverage, Spec §FR-004, Docs-02 §3.1]
- [ ] CHK012 Are response payload read ceilings (`1 MB`) and probe connect/read timeouts (`5s` / `10s`) explicitly specified to prevent memory/thread exhaustion? [Security, Spec §FR-004, Data-Model §2.4]
- [ ] CHK013 Do requirements mandate encrypting custom monitor headers at rest and masking secret values across all read endpoints, UI views, and logs? [Security, Spec §FR-003, Data-Model §2.4]
- [ ] CHK014 Is the value-free structural schema rule unambiguous that zero literal payload values from monitored responses may ever be persisted in databases, caches, message queues, or logs? [Security, Spec §FR-007, Constitution §IV]
- [ ] CHK015 Are refresh session rotation and replay/reuse revocation rules explicitly specified? [Security, Spec §FR-001, Contracts §1]

## Edge Cases & Graceful Degradation

- [ ] CHK016 Are requirements explicitly defined for empty JSON arrays (`[]`), optional fields (`< 100%` baseline presence), and high-cardinality dynamic object keys (`> 50` keys) to prevent false `BREAKING` alerts? [Edge Case, Spec §Edge Cases, Spec §SC-003]
- [ ] CHK017 Does the specification define required behavior when a JSON-baselined endpoint returns `200 OK` with an HTML error/maintenance page? [Edge Case, Spec §Edge Cases, Spec §FR-008]
- [ ] CHK018 Are graceful-degradation requirements specified when AI provider credentials are absent, invalid, or quota-exhausted so core monitoring and alerting remain 100% operational? [Exception Flow, Spec §FR-018, Spec §SC-008]
- [ ] CHK019 Is failure-isolation behavior defined when external email or webhook providers time out or return errors? [Recovery, Spec §FR-011, Plan §Review Focus]

## Cloud Quota, Storage & Swarm Readiness Consistency

- [ ] CHK020 Are global side-project scheduler Pause/Resume requirements consistent across `spec.md` (`FR-013`), `data-model.md` (`SchedulerSetting.schedulerEnabled`), and `contracts/rest-and-events.md`? [Consistency, Spec §FR-013]
- [ ] CHK021 Do architecture and plan documents enforce bounded-cardinality telemetry labels, write-on-change cache rules, and the 3-topic event stream ceiling required by free-tier quotas? [Consistency, Spec §FR-019, Constitution §V]
- [ ] CHK022 Are `D:`-drive storage redirection requirements (`D:\codes\PulseGuard`, `D:\caches\*`, `D:\DockerData`) clearly documented to protect the host `C:` drive's `16.31 GB` free space? [Dependencies & Assumptions, Constitution §V, Quickstart §1]
- [ ] CHK023 Do all parallel (`[P]`) tasks within each batch of `tasks.md` specify strictly disjoint `Owned Files` with zero file-path collisions? [Consistency, Constitution §VI, Tasks §Batches]
- [ ] CHK024 Are out-of-scope boundaries (`v1.5` MCP Server & Public SVG Badge; `v2` Webhook Replay & Elasticsearch) consistent across `01-research-verification.md`, `constitution.md`, `spec.md`, and `plan.md`? [Consistency, Spec §Assumptions, Constitution §Verified Stack]

## Notes

- Mark items `[x]` only after review confirms the requirement-quality criterion is satisfied
- Leave items unchecked when they still require clarification, correction, or reviewer evaluation
- `/speckit-implement` reads checklist checkbox state as a gate and must not modify markers
- `checklists/requirements.md` has a separate built-in lifecycle maintained by `/speckit-specify` and `/speckit-clarify`
