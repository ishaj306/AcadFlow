# AcadFlow — Project Status

**Snapshot date:** 2026-10-02
**Purpose:** Factual state of the repository at audit time. Companion to `CRITICAL_REVIEW.md` (analysis and recommendations live there).

> Working tree has **uncommitted changes** to `frontend/src/components/TimetableGrid.tsx` and `frontend/src/pages/Timetable.tsx` (lecture-in-grid feature from a prior session), not yet committed.

---

## Stack

| Layer | Tech | Port |
|---|---|---|
| Frontend | React + Vite + TypeScript, React Query, Tailwind | 5173 |
| Backend | Spring Boot (Java 21), Spring Security (JWT), JPA, Flyway | 8080 |
| Solver | FastAPI + OR-Tools CP-SAT; arithmetic feasibility pre-check; in-JVM greedy fallback | 8090 |
| DB | H2 file (dev) · PostgreSQL profile available | — |

## Runs locally?

**Yes.** Three-service stack starts and the end-to-end happy path works: configure → import → generate batches → feasibility → generate timetable (draft) → validate → approve/publish → export. Verified in-session: generated and published a conflict-free schedule from a real 140-student roster; independent validation reported 0 hard violations.

Prerequisites present locally: JDK 21, Python venv for the solver, frontend `node_modules`. Admin bootstrap works (`admin` / env-provided password). DB resets by deleting `backend/data/batchmaker.mv.db` + `.lock.db`.

---

## Feature inventory

### Implemented (verified)
- JWT auth (HS256), 4 roles (ADMIN/HOD/FACULTY/STUDENT), BCrypt, bootstrap admin
- Master data CRUD: subjects, labs, faculty (+ qualifications), students; CSV import
- Batch generation from roster
- Feasibility audit (blockers, resource checks, fix suggestions)
- Timetable generation (OR-Tools), DRAFT → approve → PUBLISHED lifecycle, versioning/lineage
- Independent conflict validation (faculty/lab/student/capacity/availability/holiday/qualification)
- PDF + XLSX export (server-side)
- Greedy fallback scheduler when solver unreachable
- Role portals, dashboard metrics, notifications, rescheduling (leave-driven)
- Flyway migrations; `ddl-auto: validate`

### Partial
- **Whole timetable** — practicals generated; theory lectures are fixed-commitment *constraints*. Grid rendering of lectures exists **only in the uncommitted working tree**.
- **Feasibility accuracy** — optimistic pre-check can disagree with the solver (false FEASIBLE → INFEASIBLE).
- **Self-service endpoints** — exist but lack object-level ownership checks.
- **Tests** — backend: 3 classes (authorization, batch-gen, CSV); solver: smoke test. No frontend/e2e tests.

### Mocked / over-named
- "Assistant" = canned timetable-query responder (not an LLM).
- "Generate 3 options" at short budgets returns near-identical feasible drafts.

### Missing
- CI pipeline; Docker/Compose; `.env.example`; deploy manifest
- Theory-lecture scheduling as an optimizer-aware concept
- Object-level authorization on scoped reads
- Pagination/search on list endpoints
- Grid-shaped (vs flat-list) PDF export

---

## Known issues (see CRITICAL_REVIEW.md for detail/severity)

| # | Issue | Area |
|---|---|---|
| 1 | Pre-check FEASIBLE but solver INFEASIBLE on slot/duration mismatch | Engine/UX |
| 2 | `generate` schedules all term practicals; `departmentId` not a scope filter | Logic |
| 3 | Practical duration snapshotted at batch generation; subject edits don't propagate | Logic |
| 4 | IDOR: scoped read endpoints (`/timetable/faculty|student|batch|lab`, `/faculty/{id}`) lack ownership checks | Security |
| 5 | Hardcoded `batchmaker/batchmaker` in `application-postgres.yml` | Security |
| 6 | No CI / container / `.env.example` | Release |
| 7 | Name split: AcadFlow / BatchMaker / "Practical Scheduler" | Consistency |
| 8 | 8 frontend lint warnings; ~808 kB bundle | Code quality |
| 9 | README test count & setup paths out of sync with repo | Docs |

---

## Configuration facts

- JWT secret: dev default in `application.yml`, overridable via `BATCHMAKER_BOOTSTRAP_ADMIN_PASSWORD` / `BATCHMAKER_SECURITY_JWT_SECRET`; access-token TTL **480 min**.
- CORS: localhost:5173–5175 only.
- H2 console: enabled in yml, **permitted only under `dev` profile** in `SecurityConfig`.
- `server.error.include-message: always` — mitigated by a custom `GlobalExceptionHandler` that returns generic messages and logs traces server-side.

---

*No application code was modified to produce this status document.*
