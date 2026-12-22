# Design decisions
This is an assignment, not a production deployment. The decisions below follow the spec's
priority order: security, correctness, search performance, tests, then polish.

## Architecture
Two independently runnable Spring Boot services and a React app, as provided by the scaffold.
There is no gateway, message broker or shared code between the services.

```mermaid
flowchart LR
  U[React + Bootstrap<br/>Vite dev server :5173] -->|POST /api/auth/login| A[auth-service :8081]
  U -->|GET /api/products/search<br/>PATCH /api/products/id/visibility<br/>Bearer JWT| C[catalog-service :8082]
  A -->|findById + BCrypt| AU[(auth.users)]
  C -->|indexed range query, count| P[(catalog.products)]
  A -. signs HS256 JWT, 30 min .-> U
  C -. verifies signature, exp, issuer, roles .-> C
```

- **auth-service** owns the `auth` database: it checks credentials and issues tokens. It knows
  nothing about products.
- **catalog-service** owns the `catalog` database: search and visibility updates. It never calls
  auth-service. It verifies tokens locally with the shared HS256 secret.
- **frontend** calls relative `/api/...` URLs. The Vite dev-server proxy forwards `/api/auth` to
  auth-service and `/api/products` to catalog-service, so the browser needs no CORS.

Inside each service the layers stay separate:
| Layer | auth-service | catalog-service |
|---|---|---|
| HTTP (status codes, request/response DTOs) | `LoginController` | `CatalogController`, `ApiExceptionHandler` |
| Business rules | `AuthService` | `SearchCriteria` (validation and normalisation), `PrefixRange`, `CatalogService` |
| Data access | `UserRepository` | `MongoTemplate` with an explicit `Query` |
| Security | `AuthConfig` (only login and health are public) | `SecurityConfig` (resource server, role rules) |

`SearchCriteria` and `PrefixRange` are pure Java with no Spring or Mongo dependency, so they are
unit-tested directly.

## Request flow
1. **Login.** The UI posts the credentials. `@Valid` rejects blank fields with 400.
   `AuthService` loads the user by `_id` and checks the password with BCrypt.
   - On success it returns `{accessToken, role}`, where `role` is read from the stored account.
   - A wrong password and an unknown user both get the same 401.
2. **Search.** The UI sends `Authorization: Bearer <token>`.
   1. The Spring Security resource server verifies the token. Search needs `ROLE_VIEWER` or `ROLE_ADMIN`.
   2. `SearchCriteria.of` validates and normalises the input.
   3. `CatalogService` runs `count` and then `find` with sort, skip, limit and projection, all in MongoDB.
   4. The response is mapped to the public `ProductView` DTO.
3. **Hide.** `PATCH` needs `ROLE_ADMIN`. `updateFirst` sets only `active`.
   - Success returns 204. If no document matched, the response is 404.
   - The UI then refetches every cached search.

## Security model
- **Passwords.** BCrypt hashes only, compared with `PasswordEncoder.matches`.
  - Unknown users are compared against a dummy hash, so both failure cases do the same BCrypt work
    and look the same to a client.
  - Passwords longer than BCrypt's 72-byte limit are rejected as 401 before reaching the encoder.
    Spring's encoder throws for them, which would have been a 500.
  - Passwords and hashes never appear in responses, logs or tokens. A test checks the logs.
- **Tokens.** The scaffold's `TokenService` issues HS256 tokens: `sub`, `iss=codewalnut-catalog`,
  `iat`, `exp` = 30 minutes and `roles=[role]`. No custom cryptography is involved.
- **Verification.** The catalog service uses Spring's `NimbusJwtDecoder` with HS256 and the default
  validators (expiry, not-before, issuer), plus one extra rule: `exp` must be present. Without that
  rule a correctly signed token with no expiry would be accepted. A test showed this: removing the
  rule makes `tokenWithoutExpiryIs401` return 200.
- **Authorisation.** The rules are deny-by-default:
  - `GET /api/products/search` needs VIEWER or ADMIN;
  - `PATCH /api/products/*/visibility` needs ADMIN;
  - `/actuator/health` is public;
  - everything else is denied.

  A missing, malformed, forged, expired, wrong-issuer or `alg:none` token gets 401. A valid token
  without the required role gets 403.
- **Browser.** The token is kept in a JavaScript module variable, never in `localStorage`,
  `sessionStorage` or cookies.
  - Signing out or any 401 clears it, together with the TanStack Query cache.
  - A page refresh requires signing in again, which the spec allows.
  - A 401 only signs the user out if it was caused by the current token, so a late response from
    an old session cannot sign out a newer one.
- **Stateless.** Both services use `SessionCreationPolicy.STATELESS`. CSRF protection is disabled
  because authentication uses a bearer header, not cookies.

## Search and index strategy
- **Normalisation.** `q` is trimmed and lowercased with `Locale.ROOT`.
  - The length limit (80) is checked after trimming and counts characters (code points), not
    UTF-16 units.
  - `category` is trimmed and must exactly match a `Category` enum name.
  - `page` must be 0–1000 and `size` 1–100.
  - A non-numeric `page` or `size` is a type-conversion error, which Spring maps to 400.
- **Literal prefix without a regex.** A prefix `p` becomes the range `nameKey >= p` and
  `nameKey < upperBound(p)`, where `upperBound` increments the last code point (carrying past
  U+10FFFF and skipping surrogates). MongoDB compares strings by code point (UTF-8 bytes), so the
  range contains exactly the keys that start with `p`. Characters such as `.`, `*`, `+` or `^` have
  no special meaning: `.*` matches nothing and `A+B` matches only FIX-005.
- **Predicate.** The query is always `active: true`, plus `category` when one is given, plus the
  prefix range when `q` is not blank.
- **Order and paging.** The sort is `nameKey` then `_id` (the tie-breaker), followed by
  `skip(page*size)` and `limit(size)`, all executed by MongoDB. The projection reads only `name`,
  `category` and `priceCents`, straight into the public DTO.
- **Total.** An exact `count` of the same filter. If `page*size` is at or past the total, the
  `find` is skipped and the response has empty `items` with the unchanged `total`.
- **Indexes.** Both are created at startup (idempotent) by `IndexConfig`:
  - `{active, nameKey, _id}` serves searches without a category;
  - `{active, category, nameKey, _id}` serves searches with a category.

  Equality fields come first, then the range and sort fields, so MongoDB returns documents already
  in order: no `SORT` stage, and `LIMIT` stops after one page. `count` is a `COUNT_SCAN` that reads
  no documents. Plans and timings are in [PERFORMANCE.md](PERFORMANCE.md).

## Error handling
- Both services return RFC 7807 `ProblemDetail` bodies (`spring.mvc.problemdetails.enabled`), with
  a `detail` message the UI can show:
  | Error | Status | `detail` |
  |---|---|---|
  | Invalid search input | 400 | the reason, e.g. "page must be between 0 and 1000" |
  | Unknown product | 404 | "Product not found" |
  | Wrong credentials | 401 | "Invalid username or password" |
  | Bad request body or type mismatch | 400 | Spring's generic message, which does not echo the input |
- A PATCH body must contain a real JSON boolean. `spring.jackson.mapper.allow-coercion-of-scalars:
  false` makes `"false"` and `0` invalid, so they return 400. A missing or `null` `active` also
  returns 400.
- Invalid input never returns 500. The tests cover each 400 case named in A7.
- The UI shows the server's `detail` when there is one, or a generic message per status
  (network error, 403, 5xx). Network errors and 5xx are retried at most twice; 4xx responses are
  not retried.

## React state strategy
- **Server state.** Handled by TanStack Query:
  - `useMutation` for login (`useLogin`) and Hide (`useHideProduct`);
  - `useQuery` for search (`useProductSearch`).
- **Session.** A small external store (`auth/session.js`) read through `useSyncExternalStore`.
  The fetch wrapper (`api/apiClient.js`) reads the token from it and clears it on 401, so no token
  is passed through props.
- **Debounce.** The query text is debounced by 300 ms (`useDebouncedValue`). A category change
  applies immediately.
- **Page reset.** The page number is stored together with the filters it belongs to
  (`usePageForFilters`). When the filters change, the page reads as 0 in the same render, so no
  request is ever sent for "new filters + old page". A `useEffect` that resets the page was
  rejected because it sends that extra request first.
- **Stale responses.** Every `(q, category, page, size)` combination is its own query key, and only
  the current key's data is rendered. The query's `signal` is passed to `fetch`, so a request that
  is no longer needed can be aborted. A late response for an old key can only update that old cache
  entry.
- **Paging UX.** `keepPreviousData` keeps the previous page on screen, dimmed, while the next one
  loads. Hide buttons and paging controls are disabled during that time.
- **Hide.** After a successful hide, all cached searches (`['products']`) are invalidated and
  refetched, so the product disappears.
- **Folders.** `api/` (HTTP only), `auth/` (session), `features/auth`, `features/products`,
  `components/` (shared UI), `hooks/`, `lib/` (query client, formatting).

## Test pyramid
| Level | What | Where |
|---|---|---|
| Unit (no Spring, no DB) | Validation and normalisation, page maths, prefix range, password checks, token claims | `SearchCriteriaTest`, `PrefixRangeTest`, `AuthServiceTest`, `TokenServiceTest` |
| Integration (full Spring context, real security filter chain, real MongoDB 7.0 via Testcontainers) | Login, every token case with really signed tokens, roles, search results, ordering and paging on the full 50,007-document seed, explain-plan assertions | `LoginIntegrationTest`, `SecurityIntegrationTest`, `SearchIntegrationTest`, `QueryPlanIntegrationTest` |
| End-to-end (Playwright, Chromium, the Compose stack) | Viewer journey, invalid login, 401, visible 500, admin hide, debounce and stale responses | `frontend/e2e/*.spec.js` |

- The catalog integration tests seed their container with the repository's own `data/seed.js`, so
  they run against the same data and indexes as Compose.
- Tests that change data restore it afterwards: `Fixtures.restore` in Java, `afterEach` in
  Playwright. The suites can be repeated.
- Some tests were checked by breaking the code they protect:
  - removing the `exp` rule makes `tokenWithoutExpiryIs401` fail;
  - setting the debounce to 0 ms makes the rapid-typing test fail, with requests for `a`, `al`,
    `alp`, `alph`.

## Alternatives considered
| Topic | Chosen | Alternative | Reason |
|---|---|---|---|
| Prefix match | Index range `[p, upperBound(p))` | `Pattern.quote` + anchored regex | The spec forbids building a regex from input; the range is also a plain index bound |
| Integration DB | Testcontainers | The shared Compose Mongo | Isolated and repeatable, and leaves the developer's data alone; costs a Docker requirement for `mvn test` |
| Paging | skip/limit with page numbers | Keyset (cursor) paging | The contract is page-based; keyset is the documented option for deeper pages |
| UI data fetching | TanStack Query | `useEffect` + `fetch` + hand-written abort/ordering | Per-key caching and cancellation are built in |
| Token storage | Memory | `localStorage` | Spec requirement; also keeps the token out of reach of injected scripts that read storage |
| Language | JavaScript (as the scaffold) | TypeScript | Kept the provided setup; JSDoc on the API functions |

## Production gaps (not implemented)
- TLS everywhere; tokens are currently sent over plain HTTP on localhost.
- Secret management and rotation: the training secret is in `compose.yaml`. In production, use a
  secret store, or asymmetric keys (RS256/ES256) with a JWKS endpoint so the catalog never holds a
  signing key.
- An identity provider (OIDC) instead of the local user collection; refresh tokens and token
  revocation (a hidden product is fine, but a stolen token stays valid until `exp`).
- MongoDB authentication, network isolation and backups.
- Rate limiting and lockout on login (BCrypt cost alone does not stop credential stuffing).
- Observability: structured logs, request ids, metrics for search latency and count cost.
- A production frontend build behind a real reverse proxy instead of the Vite dev server.
- An audit trail for hide/unhide actions.

## Known limitations
- The UI only hides; unhide is available through the API, as the spec requires.
- The exact `count` grows with the number of matches (about 13 ms MongoDB time for all 47,064
  active products); see [PERFORMANCE.md](PERFORMANCE.md).
- Error bodies for 401/403 from Spring Security are empty, so the UI uses its own messages there.
