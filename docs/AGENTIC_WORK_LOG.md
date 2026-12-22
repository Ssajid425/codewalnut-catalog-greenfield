# Agentic engineering evidence
Fill this in while working. Concise; do not paste private chats or secrets.

I built this with an AI coding agent (Kiro). Each entry in the table below records who raised the
point:
- **agent self-check**: the agent found the issue while verifying its own output, and I reviewed
  the change and the evidence;
- **my review**: the point came from my own question, request or manual testing.

## Plan and acceptance criteria
- I translated the specification into an ordered implementation plan, prioritising security, correctness, search performance, tests and polish. I directed the implementation in small, reviewable steps:

1. **Setup and baseline:** establish the local environment (JDK 21, Maven 3.9 and Docker Desktop), start the Compose stack, verify that 50,007 products were loaded and both services were healthy, and record the initial behaviour: login returned 501, search returned 401 and `mvn test` ran one starter test.
2. **Authentication (A1):** implement BCrypt credential verification, a generic 401 response, 400 responses for blank or malformed input, and JWT claims for `sub`, `iss`, a 30-minute `exp` and `roles`.
3. **Catalog security (A2):** validate JWT signature, issuer and expiry; allow VIEWER or ADMIN to search; restrict PATCH to ADMIN; and preserve the distinction between 401 and 403.
4. **Search and visibility (A3–A8):** implement input validation, literal prefix matching through `nameKey`, `active=true` visibility, MongoDB sort/skip/limit, exact count, indexes and explain-plan verification.
5. **React UI (A9–A10):** keep the token in memory, debounce searches, ensure the latest request wins, reset paging correctly when filters change, restrict Hide to admins, and handle 401/403 states.
6. **End-to-end verification:** cover the main Playwright journeys, including delayed and stale responses through request routing.
7. **Final verification:** benchmark search, document the implementation and map acceptance criteria to evidence.

## Agent interactions (at least 3 substantive examples)
| Task / prompt summary | Agent proposal | What I verified / rejected | Evidence (test / command / commit) |
|---|---|---|---|
| | | | |
## Agent interactions (at least 3 substantive examples)

**1. Implement secure login:** I instructed Kiro to implement login functionality using BCrypt password verification and ensure that invalid credentials return a generic 401 response without exposing whether a username exists. Kiro initially proposed looking up the user and returning 401 immediately if the user did not exist, otherwise comparing the BCrypt hash. During my review, I rejected this early-return approach because it could reveal valid usernames through response timing. I instructed Kiro to compare unknown users against a dummy BCrypt hash. I also identified the need to handle passwords exceeding the 72-byte BCrypt limit without producing a 500 error. Both scenarios were implemented and verified through `AuthServiceTest.unknownUserGetsSameErrorAndStillPaysBcryptCost`, `passwordOverBcryptLimitIsRejectedWithoutEncoderException`, and `LoginIntegrationTest.passwordLongerThanBcryptLimitIs401Not500`.

**2. JWT expiry validation:** I instructed Kiro to verify JWT signature, issuer and expiry validation, including rejection of tokens that do not contain an `exp` claim. Kiro initially proposed using Spring Security's default JWT validators. During my review, I questioned whether the default validators reject signed tokens without an expiry claim. I instructed Kiro to introduce explicit expiry-claim validation and add a negative test to prove the behaviour. I also verified the test by temporarily disabling the validation rule, which caused the test to fail with `expected 401 but was 200`. The validation was restored and verified through `SecurityIntegrationTest.tokenWithoutExpiryIs401` and `SecurityConfig`.

**3. Fix search pagination behaviour:** I instructed Kiro to reset pagination whenever the search query or category changes and ensure outdated requests do not affect the displayed results. Kiro initially proposed using `useEffect(() => setPage(0), [query, category])`. During my code review, I identified that this approach could trigger an unnecessary API request using the new filters with the previous page number because the effect executes after rendering. I rejected this implementation and instructed Kiro to associate pagination state with the active filter key so the page resets during the same render. I verified the final behaviour in the browser and confirmed that no request combined the new query with the old page.

**4. Verify search debounce:** I instructed Kiro to ensure that quickly typing into the search field triggers only one API request after the debounce interval. Kiro proposed a Playwright test that typed a query and asserted that only one request was sent. During my review, I questioned whether the test would genuinely detect missing debounce functionality. I instructed Kiro to validate the test by temporarily setting `SEARCH_DEBOUNCE_MS` to zero. The test correctly failed after detecting multiple requests for `a`, `al`, `alp` and `alph`. After restoring the 300 ms debounce interval, the test passed. Evidence: `frontend/e2e/search-requests.spec.js`.

**5. Improve Playwright assertions:** I instructed Kiro to review the end-to-end tests and ensure product count assertions were accurate. Kiro initially used `getByText('4 products found')`. During my review, I identified that substring matching could also match a larger count such as "47,064 products found", resulting in false positives. I instructed Kiro to use exact text matching with `exact: true` and run the complete test suite multiple times to verify stability. The suite passed three consecutive runs, resulting in 24 successful test executions. Evidence: `frontend/e2e/*.spec.js`.


## Decision / trade-off log
| Decision | Alternatives | Why | Risk / mitigation |
|---|---|---|---|
| | | | |
1. Separation of business logic and HTTP controller: I decided to keep credential-handling logic inside AuthService while keeping the controller responsible only for HTTP request and response handling. I considered implementing the entire login logic directly inside the controller, as in the starter implementation, but rejected that approach because it would tightly couple business logic with transport-layer responsibilities. Keeping the logic in AuthService also allows it to be tested independently without requiring the Spring context.

2. Standardised API error responses: I selected RFC 7807 ProblemDetail error responses instead of relying on Spring's default /error JSON response. My objective was to provide a consistent detail field that the React UI could use to display meaningful error messages. I also ensured that 400 responses do not expose or echo the original request payload. For 401 and 403 responses generated by Spring Security, the frontend handles the messages independently because those responses have empty bodies.

3. Optimised prefix search implementation: I chose a literal prefix search using an index range [prefix, upperBound) instead of an escaped anchored regular expression using Pattern.quote. This decision was based on the specification, which prohibited building a regular expression from user input. The range-based approach also provides a direct index boundary for MongoDB queries. I ensured that upper-bound calculations handle Unicode code-point edge cases correctly, with dedicated coverage in PrefixRangeTest.

4. MongoDB compound index strategy: I selected two compound indexes with equality fields placed first instead of using a single {nameKey, _id} index or a partial index. This approach supports the search and count query patterns efficiently. I verified that the explain plans showed no SORT stage, the page query could stop after retrieving the requested results, and the count query used COUNT_SCAN. Although maintaining two indexes adds some overhead during hide and unhide operations, I considered this acceptable for a read-heavy catalog application.

5. Integration testing with Testcontainers: I selected Testcontainers for integration testing instead of depending on the shared MongoDB instance running through Docker Compose. My objective was to make integration tests isolated and repeatable while ensuring they execute against a real MongoDB database rather than mocks. I also reviewed the Docker compatibility issue and addressed it through a project-level Testcontainers version update. The main trade-off is that mvn test requires Docker to be available, which is documented in the README.

6. Frontend data management using TanStack Query: I selected TanStack Query using useQuery for search operations and useMutation for login and Hide operations instead of implementing request management manually with useEffect and fetch. This provided per-key caching, request cancellation through signal, keepPreviousData, and automatic query invalidation after Hide operations. I also reviewed retry behaviour and restricted retries to network and server-side 5xx failures so that client-side 4xx errors are displayed immediately. The trade-off was introducing an additional dependency, which I considered justified by the improved request-management capabilities.

7. In-memory authentication token management: I decided to store the authentication token in a module-level in-memory store using useSyncExternalStore rather than React Context or localStorage. This approach meets the specification's requirement to keep the token in browser memory and allows the API client to clear the authentication state after a 401 response without requiring prop drilling. The trade-off is that refreshing the browser signs the user out, which is acceptable under the specification.

8. Commit and source-control strategy: I decided to organise the implementation into small, reviewable commits covering each service, frontend, Playwright tests and documentation instead of accepting one large commit for the entire implementation. I wanted to review every change in Source Control before committing it and ensure that commits reflected the actual application architecture. During development, I reorganised the commits once and verified the final content byte-for-byte against a backup branch.

## Test and performance evidence
- Commands, results, environment (Windows 11, Ryzen 5 4600H, 7.9 GB RAM, Docker Engine 29.10.2,
  MongoDB 7.0.50):
  - Baseline before any code: `POST /api/auth/login` returned 501, search without a token 401,
    `mvn test` ran the 1 starter test.
  - Tests written first:
    - against the stub, 6 of 7 login integration tests failed with `but was: 501`;
    - against the catalog stub, 26 of 62 catalog tests failed: all 20 search tests and 6 of the 16
      security tests. The 401 cases already passed because the starter denied every request; the
      pure-logic tests passed once their classes existed.
  - `mvn test`: auth-service 15 tests, catalog-service 67 tests, all passing.
  - `npm run build`: passing. `npm run test:e2e` on the Compose stack: 8 passed, and 24 of 24 with
    `--repeat-each=3`.
  - Live checks against Compose:
    - login 200 / 401 / 400;
    - A3 via the API returned FIX-001, FIX-002, FIX-003;
    - viewer PATCH 403, admin PATCH 204;
    - both search indexes present in the database.
  - Postman/Newman run of a local request collection: 35 requests, 45 assertions, 0 failures. The
    collection is not part of the repository.
  - Benchmark: 13 of 14 page-0 runs met the warmed p95 ≤ 200 ms goal (p95 36–146 ms); one early
    run measured 231 ms. Explain plans show IXSCAN with no COLLSCAN or SORT, and 20 keys / 20 docs
    for page 0. Details in [PERFORMANCE.md](PERFORMANCE.md).
- Known limitations, unverified assumptions:
  - The cause of the two slow early benchmark runs (JVM warm-up versus host memory pressure, with
    only about 0.7 GB free) is not proven.
  - Benchmarks are sequential from one client on one laptop; no concurrent-load test.
  - The UI offers Hide only; unhide is API-only, as the spec allows.
  - Deep pages use skip, so their cost grows with depth (bounded by the page ≤ 1000 cap).
- Next steps if more time:
  - Keyset pagination as an optional, constant-cost alternative for deep pages.
  - Rate limiting on login, and RS256 + JWKS so the catalog holds no signing key.
  - A concurrent-load benchmark (for example k6) and a production frontend build.
