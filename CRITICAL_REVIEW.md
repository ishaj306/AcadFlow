# AcadFlow — Critical Review

**Audit date:** 2026-10-02
**Scope:** Local working tree of the AcadFlow / BatchMaker repository (Spring Boot backend, FastAPI + OR-Tools solver, React + Vite frontend).
**Method:** Direct source inspection of configuration, security, controllers, services, the scheduling engine, the feasibility pre-check, and the frontend grid; cross-checked against an earlier independent sandbox test report. The app was run locally during this and prior sessions (three-service stack: solver 8090, backend 8080, frontend 5173).

**Convention used throughout:**
- **FACT** — what the code actually does (verified by reading it).
- **INFERENCE** — believed intent, not fully proven.
- **RECOMMENDATION** — what should change.
- **UNCLEAR — requires verification** — could not be confirmed from code read in this pass.

> Note: the working tree currently has **uncommitted changes** to `frontend/src/components/TimetableGrid.tsx` and `frontend/src/pages/Timetable.tsx` (a lecture-rendering feature added in a prior session). They are included in this review where relevant and were not altered during the audit.

---

## 1. Executive Summary

AcadFlow is a **practical/laboratory timetable generator for a single college department**. Its real engineering substance is a constraint-satisfaction scheduler (OR-Tools CP-SAT) that places student practical batches into laboratories across a weekly grid without teacher, lab, batch, or capacity clashes, backed by an independent post-generation validator, a fast feasibility pre-check, timetable versioning, conflict detection, PDF/Excel export, and role-based portals (admin, HOD, faculty, student).

**The core engine works and is non-trivial** — this is not a CRUD app pretending to be smart. In testing, it generated and published a conflict-free schedule from a real 140-student roster, and an independent re-validation confirmed zero hard violations.

The gap between "working demo" and "product someone pays for" is concentrated in four places:
1. **Scope** — it schedules *practicals only*, not the full timetable (theory lectures are a separate, non-rendered constraint). Customers think in whole timetables.
2. **Object-level authorization** — role gates exist, but several read endpoints have no ownership check (horizontal IDOR).
3. **Release engineering** — no CI, no container/deploy artifacts, hardcoded DB credentials in the postgres profile, Windows-only demo scripts.
4. **Feasibility honesty** — the fast pre-check can report FEASIBLE while the real solver returns INFEASIBLE, producing a confusing failure.

None of these require a rewrite. The stack is appropriate and the architecture is sound.

---

## 2. What AcadFlow Currently Is

**FACT.** Three services:
- **Backend** — Spring Boot (Java 21), H2 file DB in dev with a PostgreSQL profile, Flyway migrations, JPA (`ddl-auto: validate`), JWT (HS256) stateless auth, Spring Method Security (`@PreAuthorize`), controllers for timetable, batches, subjects, faculty, labs, students, config, reports, conflicts, rescheduling, notifications, fixed commitments, dashboard, workload, assistant, setup.
- **Solver** — FastAPI + OR-Tools CP-SAT, with a fast arithmetic feasibility pre-check (`feasibility.py`) and an in-JVM greedy fallback scheduler if the Python service is unreachable.
- **Frontend** — React + Vite + TypeScript, React Query, Tailwind, role-specific pages.

1. **Intended customer (INFERENCE):** a college **department** (science/CS, lab-heavy, batch-based practicals), India-oriented (SPPU-style semesters, divisions A/B, practical batches A1–A6).
2. **Users (FACT):** ADMIN (department coordinator), HOD, FACULTY, STUDENT — four seeded roles.
3. **Problem solved (FACT):** automatic, conflict-free allocation of **practical lab sessions** to batches, labs, faculty and time blocks under hard and soft constraints — the part colleges currently do by hand in Excel.
4. **Primary workflow (FACT):** configure term/days/slots → add subjects, labs, faculty (with qualifications), import students → generate practical batches → feasibility check → generate timetable (draft) → validate → approve/publish → export; plus leave-driven rescheduling.
5. **Main modules (FACT):** Master data (subjects/labs/faculty/students), Batch generation, Scheduling engine, Feasibility, Conflict validation, Versioning, Rescheduling, Reports/Export, Role portals, Notifications, Assistant (query helper).
6. **Core value proposition (INFERENCE):** "Enter your real resources and constraints, get a valid optimized practical timetable in seconds, not days."
7. **Strongest feature (FACT/INFERENCE):** the **constraint engine + independent validator + feasibility explainer**. It is real optimization with a defensible objective score and a second, independent conflict check.
8. **Weakest feature (FACT):** it only schedules **practicals**; theory lectures are modelled as "fixed commitments" that, until the uncommitted change, were **not drawn in the timetable grid at all**. The product therefore produces a partial timetable.
9. **Maturity (INFERENCE):** a **strong MVP / advanced final-year project** approaching a vertical SaaS. Core path is solid; release, security depth, and scope breadth are not.

---

## 3. Implemented vs Partial vs Missing

**Implemented (verified working):**
- JWT auth, four roles, bootstrap admin, BCrypt hashing.
- Master-data CRUD (subjects, labs, faculty w/ qualifications, students) + CSV import.
- Batch generation from roster.
- Feasibility audit (arithmetic pre-check with blockers/suggestions).
- Timetable generation (OR-Tools), draft→approve→publish lifecycle, versioning/lineage.
- Independent conflict validation (faculty/lab/student/capacity/availability/holiday/qualification).
- PDF + XLSX export (server-side).
- Fallback greedy scheduler when solver is down.
- Role portals; dashboard metrics; notifications.
- Rescheduling (leave-driven).

**Partially implemented:**
- **Whole timetable** — practicals generated; theory lectures only as fixed-commitment constraints. Grid rendering of lectures exists **only in the uncommitted working tree**.
- **Feasibility accuracy** — pre-check is optimistic; can disagree with the solver (see §11).
- **Faculty/student self-service** — pages exist, but endpoints lack ownership checks (§10).
- **Tests** — backend has 3 test classes (authorization, batch-gen, CSV) ≈ 19 tests; solver has a smoke test; **no frontend tests, no integration/e2e of the main workflow**.

**Mocked / decorative:**
- "Assistant" is a canned timetable-query responder, not an LLM assistant (INFERENCE — named to imply more than it does).
- "Generate 3 options" at short time budgets returns three variants of the same feasible schedule (FACT from prior testing).

**Missing:**
- CI pipeline, Docker/Compose, `.env.example`, deploy manifest.
- Theory-lecture scheduling as a first-class, optimizer-aware concept.
- Object-level authorization on scoped read endpoints.
- Pagination on list endpoints (students/faculty return full lists).
- Audit of who-changed-what beyond basic `Auditable` timestamps (UNCLEAR — requires verification of coverage).

---

## 4. Product Critique

### Why would someone pay for AcadFlow?
- It automates a genuinely painful, error-prone manual task: **clash-free practical/batch allocation across scarce labs**. For a department juggling 6 batches × multiple lab subjects × a handful of labs, hand-scheduling is hours of work and still produces clashes.
- It **proves correctness** — an independent validator reports zero hard violations, and a quality score makes the optimization visible. That is a real trust signal Excel cannot give.
- It **explains infeasibility** in resource terms ("add a lab → +N sessions/week"), which is genuinely useful capacity-planning.
- Exports to PDF/Excel mean it slots into existing notice-board/print workflows.

### Why would someone NOT pay for AcadFlow?
- **It doesn't produce their whole timetable.** A coordinator wants one grid with lectures *and* practicals. Today the optimizer ignores lectures; they're a side table. Until the combined grid is first-class, the buyer still maintains the "real" timetable elsewhere — so why pay?
- **Single-department, single-term mental model.** Generation schedules *all* active practicals in the current term regardless of the `departmentId` passed (FACT) — multi-department tenants will see cross-department scheduling, not isolation.
- **Setup burden.** The value only appears after entering subjects, labs, faculty qualifications, students, slots. For a one-timetable-a-semester customer, that is a steep first-run cost with no import-from-existing shortcut beyond CSV.
- **No trust infrastructure** — no CI, no backups story, hardcoded DB creds in the shipped postgres profile, no deployment path. A paying institution's IT will balk.
- **"Looks like a project"** in places (naming split AcadFlow/BatchMaker, docs out of sync, PowerShell-only automation).

---

## 5. Customer / Market Fit

**Narrowest reasonable target (INFERENCE):** the **coordinator/HOD of a lab-heavy undergraduate department** (CS/IT/science) at an Indian autonomous college running batch practicals — exactly the shape of the seed data.

**Their current alternative:** Excel/Google Sheets + manual clash-checking, often copied forward each semester, with WhatsApp/notice-board distribution.

**Why switch:** the clash-checking and lab-capacity juggling is the expensive part, and AcadFlow does it in seconds with a correctness guarantee and an infeasibility explanation. That is a concrete, demonstrable time saving on a recurring, dreaded task.

**Why they might not:** switching cost is front-loaded (data entry) and the output is currently partial (practicals only). The wedge has to be "we take your lab-allocation pain away this semester," not "replace your whole timetabling process."

---

## 6. UX Audit

| Problem | Why it matters | Who | Severity | Recommendation |
|---|---|---|---|---|
| Feasibility says FEASIBLE, then generation fails INFEASIBLE | Destroys trust in the headline feature; user has no path forward | Admin/HOD | **HIGH** | Make the pre-check honest about slot/duration alignment, or run a quick real solve; surface the specific blocker (§11) |
| Lectures invisible in the published grid (committed code) | The output looks incomplete vs. a real college timetable | All | **HIGH** | Land the lecture-in-grid change (already prototyped in working tree) |
| First-run requires deep setup before any value | Users bounce before seeing the magic | New admin | **MEDIUM** | Guided setup checklist exists; add a one-click "load sample department" and a "duplicate last term" path |
| "Generate 3 options" can return near-identical drafts at low time budget | Implies choice that isn't there | Admin | **MEDIUM** | Label results FEASIBLE / OPTIMIZED / OPTIMALITY-UNKNOWN; disable/soften "3 options" below a time threshold |
| List screens unpaginated | Slows/wedges at hundreds of students | Admin | **MEDIUM** | Server-side pagination + search on students/faculty |
| Export is a flat list, not the grid layout | Printed output doesn't match the on-screen timetable people expect | All | **MEDIUM** | Add a grid-shaped PDF (the on-screen layout), not just a sorted table |

---

## 7. UI Audit

**Verdict: between (C) Modern SaaS MVP and (B) generic admin dashboard, leaning MVP.** The timetable grid is the strongest surface — color-coded subjects, stacked parallel batches, per-cell faculty/lab, a real validation panel with semantic status (score, hard-violation count, lab utilisation, workload balance). That reads as considered product design, not a toy.

- **Good:** consistent navy system, clear table hierarchy, status pills, the validation summary as a KPI row, filters on the grid, export controls grouped.
- **Generic:** the left-sidebar + top-term-bar shell is standard admin-template; dashboard stat cards are conventional.
- **Underdesigned:** empty/first-run states; the flat-list export; lecture cells only exist in the uncommitted change.
- **Inconsistent:** product name (AcadFlow vs BatchMaker vs "Practical Scheduler" in the login/header).
- **Concrete improvements:** (1) ship the combined grid as the canonical view; (2) a print stylesheet so "Print" yields a clean one-page grid; (3) resolve the name/brand to one; (4) make the feasibility result visually distinguish "schedulable / tight / not schedulable" (the panel already supports it — lean into it).

---

## 8. Architecture Audit

**Overall: clean, layered, appropriate.** UI → REST controllers → services → (solver client | validator) → JPA repositories. The scheduling algorithm lives in a separate Python service, not in the UI or controllers — exactly the separation the spec calls for.

| Issue | Severity | Note |
|---|---|---|
| `generate` ignores `departmentId` for scoping — schedules **all** active practicals in the term; `departmentId` only labels the result | **HIGH** | FACT. Breaks multi-department isolation; surprised a user in this session. Either filter practicals by department or document single-tenant-per-term explicitly. |
| Practical **duration is snapshotted** onto the batch/practical at generation time; editing the subject's duration afterward silently has no effect until batches are regenerated | **MEDIUM** | FACT. A correctness foot-gun; should re-derive or warn. |
| Feasibility pre-check and solver use different notions of "fits" | **MEDIUM** | FACT. See §11. |
| No pagination/streaming on large reads | **MEDIUM** | Scales poorly past a few hundred rows. |
| Fallback greedy scheduler duplicates constraint logic that also lives in the solver | **LOW** | Reasonable as a resilience feature; keep, but test it (it is a second code path that can publish a timetable). |
| Name split AcadFlow/BatchMaker across package, config, UI | **LOW** | Maintainability/brand clarity. |

No evidence of giant god-components in the backend; services are cohesive. The frontend `Timetable.tsx` is large but organized.

---

## 9. Database Audit

**FACT.** Flyway-managed schema, `ddl-auto: validate` (Hibernate only validates — good), UTC timestamps, `Auditable` base for created/updated metadata.

- **Good:** migrations exist (contrary to any "no migrations" assumption); FK relationships enforced — e.g., a batch referenced by a timetable **cannot** be deleted (observed 409 on attempted delete), which is correct referential integrity.
- **Risks / to verify (UNCLEAR — requires verification of the migration DDL):**
  - Unique constraints on natural keys (subject_code, employee_code, roll_number, lab_code) — import logic implies they exist; confirm they are DB-level, not just app-level.
  - Indexes on hot query columns (term_id, department_id, day_of_week, slot ids) for the grid/validation queries.
  - Soft-delete vs hard-delete policy — `deactivate` endpoints suggest soft state for faculty/students; confirm timetables/batches aren't hard-deletable in ways that orphan history.
- **Recommendation:** publish the schema/ERD in docs; add explicit indexes for the scheduling read paths; confirm every natural key has a DB unique constraint.

---

## 10. Security Audit

**Baseline is genuinely good:** stateless JWT, BCrypt(10), method-level `@PreAuthorize` across 14 controllers (74 occurrences), structured auth/denied responses, CORS restricted to localhost origins, H2 console permitted **only** under the `dev` profile, default JWT secret rejected outside dev (per COMMANDS.md), and a catch-all exception handler that returns a **generic** message and logs the trace server-side (so no stack-trace leakage).

### SECURITY FINDINGS

**S1 — Missing object-level authorization (horizontal IDOR) on scoped reads — Severity: HIGH (for a multi-user deployment)**
- **Issue (FACT):** `GET /api/timetable/faculty/{facultyId}`, `/student/{studentId}`, `/batch/{batchId}`, `/lab/{labId}`, `/division`, and `GET /api/faculty/{id}` / `GET /api/faculty/{id}/availability` have **no ownership check**. Any authenticated user (including a STUDENT) can pass an arbitrary id and read that person's schedule, a faculty member's record (incl. email), or another faculty's availability.
- **Attack scenario:** a logged-in student iterates `facultyId` / `studentId` and enumerates every person's timetable and faculty contact details.
- **Affected area:** `TimetableController` scoped views; `FacultyController` `{id}` and `{id}/availability`.
- **Fix:** enforce that FACULTY/STUDENT callers may only read their own linked entity (resolve the principal → faculty/student id and compare), or restrict these endpoints to ADMIN/HOD and give self-service endpoints a `/me` form.

**S2 — Hardcoded PostgreSQL credentials in the shipped profile — Severity: HIGH**
- **Issue (FACT):** `application-postgres.yml` contains `username: batchmaker` / `password: batchmaker`.
- **Scenario:** the production profile ships with a known default password.
- **Fix:** use `${DB_USER}` / `${DB_PASSWORD}` placeholders, fail fast if unset, add `.env.example`.

**S3 — Leave-filing / self-service write ownership — Severity: MEDIUM — UNCLEAR, requires verification**
- **Issue:** `POST /api/faculty/leaves` allows FACULTY, and `GET /api/faculty/{id}/availability`/leaves allow FACULTY, but it was not verified whether the service pins the operation to the caller's own faculty id. If not, a faculty could file/alter another's leave or availability (which then feeds rescheduling).
- **Fix:** verify and enforce caller == target faculty for all FACULTY-role writes/reads.

**S4 — Long-lived access tokens, no refresh rotation evidence — Severity: MEDIUM**
- **Issue (FACT):** access token TTL is **480 minutes (8h)**; a `/refresh` endpoint is permitted but token-revocation/rotation strategy is UNCLEAR.
- **Fix:** shorten access TTL, add refresh rotation/revocation, especially before storing real student PII.

**S5 — `server.error.include-message: always` / `include-binding-errors: always` — Severity: LOW (mitigated)**
- **Issue (FACT):** set globally. The custom `GlobalExceptionHandler` intercepts application exceptions and returns generic messages, so this mainly affects Spring's fallback error path and validation binding details. Lower risk than a surface read suggests, but still best restricted to dev.
- **Fix:** move these to the dev profile only.

**S6 — CSV import / file upload hardening — Severity: LOW — UNCLEAR**
- 10 MB multipart cap exists. Content-type/row-count/formula-injection handling on CSV export (`=cmd` style) not verified.
- **Fix:** verify CSV cells are sanitized on export; cap row counts on import.

> No secrets were exfiltrated or reproduced beyond the committed default dev values already in the repo.

---

## 11. Business Logic Audit

- **Approval lifecycle (FACT, good):** generation always yields a DRAFT; publishing requires explicit approve; a published timetable's batches are FK-protected from deletion. This is correct and prevents silent corruption.
- **Independent validation (FACT, good):** conflicts are re-checked against the DB after generation, not trusted from the solver's own report.
- **Feasibility ↔ solver disagreement (FACT, the key logic bug):** `feasibility.py` computes capacity as `run_length // duration` and can report **FEASIBLE** when the real solver cannot place a practical because the duration does not align to the actual slot boundaries (e.g., a 120-min practical against 210-min teaching blocks). Result: a confusing `NO_FEASIBLE_SCHEDULE` after a green pre-check. **This is the single most damaging correctness/UX gap.**
- **Department scoping (FACT):** `generate` schedules every active practical in the term; the `departmentId` argument does not restrict the set. Multi-department data will co-schedule.
- **Duration snapshotting (FACT):** changing a subject's duration after batches exist has no effect until regeneration — a state-consistency trap.
- **Lectures (FACT):** whole-class lectures are constraints that block faculty/lab time but are not part of the optimized output and (in committed code) not rendered — so the published artifact under-represents the real week.

---

## 12. Edge Case Failures

- **Empty database:** handled — bootstrap creates roles + admin; setup checklist guides. (Good.)
- **Pre-check green, solver red:** **fails confusingly** (see §11). HIGH.
- **Duration/slot mismatch:** silent infeasibility. HIGH.
- **Delete a batch used by any timetable (even a draft):** 409 (correct), but the UI reason is a generic "duplicate/conflict" message — misleading. MEDIUM.
- **Large roster (thousands):** unpaginated lists + full-term solves — likely slow/unwieldy. MEDIUM — UNCLEAR at what N it degrades.
- **Double-click generate / concurrent generate:** produces multiple drafts; no obvious idempotency guard. MEDIUM — UNCLEAR on locking.
- **Solver down:** greedy fallback engages with a warning (good), but the fallback path is under-tested.
- **Cross-department term:** co-scheduling (see §11).
- **Mobile:** grid is wide; horizontal scroll exists but the dense grid is hard on phones. LOW/MEDIUM.

---

## 13. Performance

- **N+1 risk** in enrichment (mapping solver results back to subject/batch/faculty/lab names) — verify repositories batch-fetch rather than per-entry lookups. MEDIUM — UNCLEAR.
- **Unpaginated list endpoints** — the main realistic scaling issue. MEDIUM.
- **Frontend bundle ≈ 808 kB** (above Vite's 500 kB warning) — route-level code splitting would help. LOW/MEDIUM.
- **Solver time budget** — bounded (good); at very short budgets quality drops (surfaced as warnings).
- Nothing here warrants premature optimization; pagination and a check for N+1 in the enrich path are the only items worth doing before real data volume.

---

## 14. Code Quality

- **Backend:** cohesive services, clear DTOs, thoughtful comments on non-obvious logic (the feasibility/engine files are genuinely well-documented). This is above typical student quality.
- **Smells:** product-name split (AcadFlow/BatchMaker/"Practical Scheduler"); duplicated constraint logic between solver and fallback; large `Timetable.tsx`; 8 frontend lint warnings (Fast-Refresh exports, React-hook deps) — the hook-deps warnings deserve a real look, not blanket suppression.
- **Docs out of sync (FACT):** README test count vs actual; Windows-only paths in generic setup blocks.
- **Tests:** backend 3 classes (authorization, batch-gen, CSV); solver smoke test; **no frontend tests, no e2e**. The hardest, most valuable code (the engine, the validator, the feasibility edge cases) is under-tested relative to its importance.

---

## 15. Production Readiness

| Area | Status | Why |
|---|---|---|
| Product | **NEEDS WORK** | Strong core, but practicals-only output and department scoping limit "whole product" fit |
| UX | **NEEDS WORK** | Feasibility honesty + lectures-in-grid are the blockers |
| UI | **REASONABLY READY** | Grid + validation panel are MVP-grade; brand/empty-states aside |
| Architecture | **REASONABLY READY** | Clean layering, right stack, solver isolated |
| Database | **REASONABLY READY** | Flyway + validate + FK integrity; confirm indexes/uniques |
| Security | **NEEDS WORK** | Good baseline, but IDOR on scoped reads + hardcoded prod creds |
| Performance | **NEEDS WORK** | Pagination + N+1 check before real volume |
| Reliability | **NEEDS WORK** | Fallback exists but under-tested; no idempotency guard verified |
| Testing | **NOT READY** | Engine/validator/feasibility under-tested; no FE/e2e |
| Documentation | **NEEDS WORK** | Out of sync; no ERD/API reference parity |
| Deployment | **NOT READY** | No CI, no Docker/Compose, no `.env.example`, PowerShell-only scripts |
| Business readiness | **NOT READY** | No pricing/tenancy/onboarding story; single-tenant assumptions |

---

## 16. P0 — Must fix before showing to a real customer

1. **Make feasibility honest** (or remove the false green): detect slot/duration misalignment in the pre-check, or run a bounded real solve, and show the specific blocker. (§11)
2. **Render lectures in the published grid** so the output looks like a whole timetable. (Prototype already in the working tree — finish and land it.)
3. **Resolve department scoping** of `generate`, or explicitly constrain the demo to one department so a customer never sees cross-department co-scheduling. (§8/§11)
4. **One product name** across UI/config/docs.

## 17. P1 — Must fix before charging money

1. **Object-level authorization (S1)** on all scoped read endpoints + verify self-service write ownership (S3).
2. **Remove hardcoded DB credentials (S2)**; add `.env.example` + fail-fast on missing secrets.
3. **CI pipeline** (backend tests + solver smoke + FE type-check/build/lint on every push).
4. **Tests for the engine/validator/feasibility** (including the pre-check-green/solver-red case) and the fallback scheduler.
5. **Pagination + search** on students/faculty; check the enrich path for N+1.
6. **Shorten token TTL / refresh rotation (S4).**
7. **Grid-shaped PDF export** matching the on-screen layout.

## 18. P2 — Valuable improvements

1. Theory lectures as a first-class, optimizer-aware concept (not just a blocking constraint).
2. "Duplicate last term" and "load sample department" onboarding accelerators.
3. Container/Compose + a documented deploy path.
4. Portable (bash/python) demo automation to replace PowerShell-only scripts.
5. Code-split the frontend bundle; clear the 8 lint warnings.
6. ERD + API reference in docs; sync README.

## 19. P3 — Nice to have

1. Real assistant (LLM) vs the current canned query helper.
2. Multi-term history/analytics.
3. Email/notification delivery of published timetables.
4. Accessibility pass (keyboard, contrast, mobile grid).

---

## 20. Features to Remove / Postpone

- **"Generate 3 options" at low time budgets** — remove or gate until it produces materially different drafts; today it over-promises.
- **"Assistant"** — either make it real or rename it to "Timetable lookup" so it stops implying AI.
- **Multi-department ambition** — postpone; commit to single-department-per-term until scoping is real.
- **Notifications module** — postpone polish until the core timetable is whole.
- Prefer **8 excellent features** (configure → batches → feasibility → generate → validate → publish → combined grid → export) over breadth.

---

## 21. Recommended Product Direction

Position AcadFlow as **"lab-allocation and practical timetabling for a department"**, not "institutional timetabling." Win the semester by removing the lab-clash pain, output a *whole-week grid* (practicals + lectures), guarantee zero clashes with the independent validator, and export a print-ready grid. Expand to theory optimization and multi-department only after that wedge is loved. Keep the stack — it is correct for the job.

## 22. Recommended Demo Flow (10 minutes)

1. **Problem (1 min):** show a messy Excel lab timetable; name the clash pain.
2. **Resources (2 min):** show subjects, labs, faculty-with-qualifications, imported roster already loaded (don't type live).
3. **Generate batches (1 min):** one click → batches from the real roster.
4. **Feasibility (1 min):** show the resource audit and an infeasibility *fix* suggestion — capacity planning as a feature.
5. **Generate (2 min):** one click → draft timetable, show the **quality score** and **0 hard violations** from the *independent* validator.
6. **Combined grid (1.5 min):** the whole week — practicals + lectures (land the grid change first).
7. **Publish + export (1.5 min):** approve, then a print-ready PDF/Excel.

**Where the demo currently breaks:** step 4→5 if the pre-check disagrees with the solver (§11); step 6 if lectures aren't rendered (committed code). Fix those two and the demo lands.

## 23. Exact Next Steps

1. Land the **lectures-in-grid** change (already prototyped) and add a **grid-shaped PDF**.
2. Fix **feasibility honesty** for slot/duration alignment.
3. Add **object-level authz** (S1) and remove **hardcoded creds** (S2).
4. Add a **CI workflow** + **engine/validator tests** incl. the false-feasible case.
5. Pick **one name**; sync the README.
6. Only then: pagination, onboarding accelerators, deploy artifacts.

---

### Named conclusions

- **Biggest Strength:** the real constraint engine + independent validator + feasibility explainer — provable, conflict-free practical scheduling, not a CRUD facade.
- **Biggest Weakness:** it produces a *partial* timetable (practicals only; lectures unrendered in committed code), so it doesn't yet match the "whole timetable" the customer pictures.
- **Biggest Business Opportunity:** the **combined whole-week grid with a zero-clash guarantee and print-ready export** — the thing a department would actually adopt and pay for each semester.
- **Biggest Technical Risk:** the **feasibility pre-check disagreeing with the solver** (green then INFEASIBLE), which undermines trust in the headline feature.
- **Biggest Security Risk:** **missing object-level authorization (horizontal IDOR)** on the scoped read endpoints, letting any authenticated user read others' schedules/records.
- **Most Important Next Step:** make feasibility honest **and** render lectures in the grid — the two fixes that turn a convincing demo into a convincing product.
