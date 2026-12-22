# CodeWalnut | Java Full Stack Hiring Challenge — Greenfield Build

**Track:** Java / Spring Boot / React / MongoDB · **Timebox:** 4–8 hours · **Target:** 2027 agentic engineering

> **Candidate solution** (branch `candidate/sajid-solution`). The sections "Solution status" to
> "Acceptance coverage map" describe this solution. The original assignment brief follows
> unchanged from "Your mission" onwards.

## Solution status
| Area | Status |
|---|---|
| Login with BCrypt and JWT issuance (auth-service) | Complete |
| Token verification and role rules (catalog-service) | Complete |
| Indexed prefix search, validation, paging, exact totals | Complete |
| Admin visibility update (hide/unhide API) | Complete |
| React UI: sign-in, search, paging, Hide, error states | Complete (UI hides only; unhide is API-only, as the spec allows) |
| Java unit and integration tests | Complete: 82 tests |
| Playwright end-to-end tests | Complete: 8 tests |
| Benchmark and query-plan evidence | Complete, with one honest miss; see [PERFORMANCE.md](docs/PERFORMANCE.md) |
| Outstanding | Nothing from the spec. Production gaps are listed in [DECISIONS.md](docs/DECISIONS.md) |

Changes to the provided setup:
- Root `pom.xml` pins Testcontainers 1.21.4. The version managed by Spring Boot 3.5.0 cannot talk
  to Docker Engine 29.
- `@tanstack/react-query` was added to the frontend.
- `frontend/playwright.config.js` defaults to `http://127.0.0.1:5173` instead of `localhost`.

Docs: [design decisions](docs/DECISIONS.md) · [performance evidence](docs/PERFORMANCE.md) ·
[agentic work log](docs/AGENTIC_WORK_LOG.md)

## Run the solution
Prerequisites are the same as in "Quick start" below. **Docker must be running for `mvn test`**,
because the integration tests start a real MongoDB 7.0 container (Testcontainers).

```sh
docker compose up -d --build
docker compose ps                     # mongo (healthy), auth-service, catalog-service, frontend: Up
```
Open http://localhost:5173 and sign in as `viewer` / `ViewerDemo123!` (search only) or
`admin` / `AdminDemo123!` (search and Hide). The token is kept in memory only, so refreshing the
page asks you to sign in again.

**Windows:** use `127.0.0.1` instead of `localhost` for command-line clients (curl, Python, Node).
Compose publishes the ports on IPv4 only, and Windows tries IPv6 `::1` first. With `localhost`,
each new connection waits about 2 s, or fails with Node.

### Development loop on Windows (PowerShell)
```powershell
docker compose up -d mongo
$env:JWT_SECRET = "local-training-only-not-a-prod-secret-1234567890"
mvn -pl auth-service spring-boot:run
# second terminal, same JWT_SECRET:
$env:JWT_SECRET = "local-training-only-not-a-prod-secret-1234567890"
mvn -pl catalog-service spring-boot:run
# third terminal:
cd frontend
npm ci
npm run dev
```
The Linux/macOS commands are under "Development loop" below.

## Test the solution
Run from the repository root.

| What | Command | Needs | Expected |
|---|---|---|---|
| Java unit and integration tests | `mvn test` | Docker running (Testcontainers pulls `mongo:7.0`) | auth-service 15 tests, catalog-service 67 tests, `BUILD SUCCESS` |
| Frontend build | `cd frontend; npm ci; npm run build` | Node 22 | build succeeds |
| Playwright | `cd frontend; npx playwright install chromium; npm run test:e2e` | Compose stack up with a clean seed | `8 passed` |
| Benchmark (Windows) | `$env:AUTH_URL="http://127.0.0.1:8081"; $env:CATALOG_URL="http://127.0.0.1:8082"; python scripts/benchmark.py --runs 60 --warmup 5` | Compose stack up | JSON with p50/p95/max |
| Benchmark (Linux/macOS) | `python3 scripts/benchmark.py --runs 60 --warmup 5` | Compose stack up | JSON with p50/p95/max |

- The tests restore any fixture they hide, so they can be repeated.
- If you hide products by hand in the UI, unhide them before running Playwright or the benchmark:
  `PATCH /api/products/{id}/visibility` with `{"active": true}` and an admin token. The other
  option is `docker compose down -v` followed by `docker compose up --build`, which deletes the
  local data volume.
- The catalog integration tests seed their own container from `data/seed.js`, so they don't touch
  the Compose database.

## Acceptance coverage map
| ID | Requirement | Automated evidence | Other evidence |
|---|---|---|---|
| A1 | Viewer login issues a JWT; wrong password and unknown user both 401 | `LoginIntegrationTest`: `viewerLoginIssuesSignedTokenWithServerDerivedRole`, `wrongPasswordAndUnknownUserGetIdenticalGeneric401`, `blankMissingOrMalformedInputIs400`, `passwordsNeverReachLogsOrErrorBodies`; `AuthServiceTest`; `TokenServiceTest`; Playwright `invalid credentials show a generic error...` | |
| A2 | Missing/invalid/expired token 401; viewer PATCH 403; admin hide 204 and unhide restores; unknown id 404 | `SecurityIntegrationTest`: `missingOrMalformedTokenIs401`, `tamperedPayloadIs401`, `unsignedAlgNoneTokenIs401`, `tokenSignedWithAnotherSecretIs401`, `expiredTokenIs401`, `tokenWithoutExpiryIs401`, `wrongIssuerIs401`, `validTokenWithoutRequiredRoleIs403`, `viewerCannotChangeVisibility`, `adminHideRemovesFromSearchForBothRolesAndUnhideRestores`, `unknownProductIs404`, `invalidVisibilityBodyIs400` | Removing the `exp` rule makes `tokenWithoutExpiryIs401` fail (work log) |
| A3 | `" ALPHA "` + TOOLS returns FIX-001, FIX-002, FIX-003 in order, never FIX-004 | `SearchIntegrationTest`: `a3_trimmedCaseInsensitivePrefixWithCategoryReturnsActiveFixturesInOrder`, `a3_hiddenProductIsNeverReturned`, `a3_itemsExposeOnlyPublicFields`; Playwright `viewer signs in, filters...` | |
| A4 | `A+B` returns only FIX-005; `.*` returns zero | `SearchIntegrationTest.a4_regexCharactersAreLiteral`; `PrefixRangeTest` | |
| A5 | OFFICE + alpha returns FIX-007; category `TO` returns 400 | `SearchIntegrationTest.a5_officeCategoryAndInvalidCategory`; `SearchCriteriaTest.categoryIsTrimmedAndCaseSensitive` | |
| A6 | size=2: page 0 FIX-001/002, total 3, totalPages 2; page 1 FIX-003; page 2 empty with total 3 | `SearchIntegrationTest.a6_paginationIsAppliedInDatabaseWithStableTotals`; `SearchCriteriaTest.totalPagesIsCeilingAndZeroWhenEmpty` | |
| A7 | Negative page, page 1001, size 0, size 101, q over 80, non-numeric size: 400. No matches: total 0, totalPages 0 | `SearchIntegrationTest`: `a7_invalidParametersAre400`, `a7_queryLongerThan80CharactersAfterTrimIs400`, `a7_noMatchesHasZeroTotalAndZeroPages`, `boundaryPageAndSizeAreAccepted`; `SearchCriteriaTest` | |
| A8 | Broad search uses Mongo filter, sort and limit on 50,007 documents, with no application-side materialisation | `QueryPlanIntegrationTest.searchUsesIndexWithoutCollectionScanOrInMemorySort` (IXSCAN, no COLLSCAN or SORT, docs examined ≤ page size); `SearchIntegrationTest.defaultsAndBlankQueryMatchAllActiveProducts`, `sortIsNameKeyThenIdAcrossPages` | Benchmark results and `explain("executionStats")` in [PERFORMANCE.md](docs/PERFORMANCE.md) |
| A9 | UI login, search/filter, paging, no results, invalid credentials; debounce; latest query wins; filters reset the page | Playwright: `viewer signs in, filters, pages through results and sees no Hide control`, `invalid credentials show a generic error...`, `rapid typing sends one request...`, `a delayed response for an older query never replaces newer results` | Setting the debounce to 0 makes the rapid-typing test fail (work log); manual browser check |
| A10 | Admin hides via UI and viewer cannot; hidden product excluded; 401 clears auth; API failure visible | Playwright: `admin hides a product and it disappears...`, `viewer signs in...` (no Hide control), `a 401 from the catalog clears the session...`, `a failing search API is shown...` | Manual browser check: admin hid FIX-007 and it was gone for viewer too |

## Your mission
Build a performance-oriented, secure product search experience from a clean scaffold. The infrastructure, service boundaries, fixture data, DTOs and signing helper are provided; the main business functionality is intentionally unimplemented.

Read [the complete specification](docs/SPEC.md) and implement the required behaviors in priority order. The exercise is fictional; no customer or production data is used.

## Stack and boundaries
- Java 21, Spring Boot 3.5, Maven multi-module backend
- Auth service (8081): MongoDB auth database, BCrypt credentials, JWT issuance
- Catalog service (8082): separate MongoDB catalog database, search and admin visibility update
- React 19 + Vite + Bootstrap 5 (5173), browser calls two services through the Vite dev proxy
- MongoDB 7.0, 50,007 deterministic products, Docker Compose
- JUnit 5, Mockito, Spring Security testing and Playwright (starter tests are deliberately minimal)

## Quick start
Prerequisites: Git, Docker Engine/Desktop with Compose v2, network access to pull images and resolve dependencies. For iterative local development: JDK 21, Maven 3.9+, Node.js 22 LTS, npm, Python 3 (benchmark). Windows users may use PowerShell or WSL; use the shell-appropriate environment-variable syntax.

Clone the public assignment repository:
```sh
git clone https://github.com/CW-Codewalnut/codewalnut-catalog-greenfield.git
cd codewalnut-catalog-greenfield
git switch -c candidate/solution
docker compose up --build
```
If you received an offline Git bundle instead, replace the clone command with `git clone codewalnut-catalog-greenfield.bundle`.

First startup may take several minutes for dependency downloads and data seeding. In another terminal:
```sh
docker compose ps
curl http://localhost:8081/actuator/health
curl http://localhost:8082/actuator/health
docker compose exec mongo mongosh catalog --eval 'db.products.countDocuments({})'
```
Open http://localhost:5173. Expected data count: **50,007**. Search and login are not implemented initially (501/403 by design); service health and app shell should work.

Local-only accounts (seeded by auth service):
| Username | Password | Role |
|---|---|---|
| viewer | ViewerDemo123! | VIEWER |
| admin | AdminDemo123! | ADMIN |

The Compose signing secret is a known training-only value, not for real deployments. Do not commit real credentials, tokens, or external customer data. Mongo is bound to localhost; its training config has no access control.

### Development loop
Use Docker for everything, or run only Mongo via Docker and services from your IDE/terminals.
Set the SAME JWT_SECRET in both local backend processes (e.g. the training value in compose.yaml);
defaults point to localhost and separate databases.
```sh
docker compose up -d mongo
# Linux/macOS/WSL example:
export JWT_SECRET=local-training-only-not-a-prod-secret-1234567890
mvn -pl auth-service spring-boot:run
# separate terminal with same JWT_SECRET:
mvn -pl catalog-service spring-boot:run
# separate terminal:
cd frontend
npm ci
npm run dev
```
Do not run local processes on ports already occupied by Compose services. Rebuild/restart changed containers when using full Compose.
To reset only this exercise's local seeded data (destructive to its local Compose volume):
`docker compose down -v`, then `docker compose up --build`.

## Expectations
1. Read the acceptance criteria; create a short plan and use an AI coding agent as a collaborator.
2. Implement end-to-end functionality; prioritize correct auth, indexed search, and clean UI before enhancements.
3. Measure performance on the full dataset; record truthful commands/results and explain the query plan.
4. Add automated Java unit and API/integration tests, plus Playwright end-to-end cases. Do not bypass security in the application to make tests pass.
5. Review AI-generated code, validate assumptions, and demonstrate you understand every change.
6. Use small, meaningful Git commits. Do not edit the specification to weaken requirements.

## Suggested 6-hour plan (adjust within 4–8 hours)
| Time | Work |
|---|---|
| 30 min | Setup, read spec, plan and baseline |
| 60 min | Authentication, authorization and regression tests |
| 90 min | Search, indexes, pagination and error handling |
| 60 min | React/Bootstrap UX and request lifecycle |
| 75 min | Unit, integration and end-to-end tests |
| 45 min | Benchmark, review, docs, final commit |

## Verify and submit
```sh
mvn test
cd frontend
npm ci
npm run build
npx playwright install chromium
npm run test:e2e
cd ..
python3 scripts/benchmark.py --runs 60 --warmup 5
```
Run Playwright with the stack up; document any extra test prerequisites (e.g., Docker-backed integration tests).
Starter tests only check a DTO and the app shell; **a green starter suite does not mean the specification passes**.
Submit the solution branch or fork as instructed by the recruiter (PR preferred), plus:
- Updated README with exact run/test commands and any setup changes.
- [Design decisions](docs/DECISIONS.md), including trade-offs, known limitations and architecture.
- [Agentic work log](docs/AGENTIC_WORK_LOG.md) with at least three substantive, verified examples.
- [Performance evidence](docs/PERFORMANCE.md), including real results or an honest explanation if blocked.
- Acceptance coverage map: requirement → test or evidence.
- Clean Git status, no build outputs, secrets or private AI conversation transcripts.

Stop at the timebox. Clearly mark completed, partial and outstanding items; honesty and prioritization matter. Optional extras do not compensate for core correctness. Be prepared for a live code walkthrough and a small follow-up change.
