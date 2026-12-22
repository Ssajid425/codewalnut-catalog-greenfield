# Performance evidence

Record hardware, Docker/Mongo versions, data count, benchmark command, query and page size,
warm-up and measured request counts, p50/p95/max (milliseconds), before/after if applicable.
Keep correctness constant; record total and returned count. Do not report invented measurements.

All numbers below were measured on 2026-12-22 on the machine described in the next section,
against the Docker Compose stack with the full seed. Nothing is estimated.

## Environment
| Item | Value |
|---|---|
| CPU | AMD Ryzen 5 4600H, 6 cores / 12 threads |
| RAM | 7.9 GB total; about 0.7 GB free while benchmarking (Docker Desktop, the IDE and a browser were running) |
| Disk | SSD (SK hynix 256 GB) and HDD (WD 1 TB) installed; which one holds Docker's data was not checked |
| OS | Windows 11 Home, build 26300 |
| Docker | Docker Desktop, Engine 29.10.2, Compose v5.8.1; Linux VM with 12 CPUs and 3.76 GiB RAM |
| MongoDB | 7.0.50 (`mongo:7.0` image), no authentication, default WiredTiger cache |
| Services | auth-service and catalog-service as built by `docker compose up --build` (Java 21, Spring Boot 3.5.0) |
| Client | Python 3.13.14, `scripts/benchmark.py` unchanged |
| Data | `catalog.products`: 50,007 documents, 47,064 active; all fixtures in their seeded state |
| Indexes | `_id_`, `active_nameKey_id` `{active:1, nameKey:1, _id:1}`, `active_category_nameKey_id` `{active:1, category:1, nameKey:1, _id:1}` |

## Commands
From the repository root, with the stack running:
```powershell
# Windows PowerShell: use 127.0.0.1 (see "Windows localhost pitfall" below)
$env:AUTH_URL = "http://127.0.0.1:8081"
$env:CATALOG_URL = "http://127.0.0.1:8082"
python scripts/benchmark.py --runs 60 --warmup 5                                   # default: q="Item 0", TOOLS
python scripts/benchmark.py --query= --category= --runs 60 --warmup 5              # broadest: all active products
python scripts/benchmark.py --query=item --category= --runs 60 --warmup 5          # broad prefix, no category
```
```sh
# Linux/macOS/WSL
python3 scripts/benchmark.py --query "Item 0" --category TOOLS --runs 60 --warmup 5
```
The script logs in as `viewer`, sends 5 warm-up requests and then 60 sequential
`GET /api/products/search?...&page=0&size=20` requests, and fails if a response does not contain
exactly 20 items or if `total` changes between requests.

## Results
Each row is one complete run of 60 measured requests after 5 warm-up requests, page 0, size 20.
Every response contained 20 items, and `total` stayed the same within each run.

| Query | Run | total | p50 ms | p95 ms | max ms |
|---|---|---|---|---|---|
| `Item 0`, TOOLS (default) | 1 | 15,686 | 32.36 | 146.14 | 362.11 |
| | 2 | 15,686 | 31.98 | **231.40** | 684.53 |
| | 3 | 15,686 | 17.32 | 62.06 | 119.04 |
| | 4 | 15,686 | 20.10 | 40.97 | 204.30 |
| | 5 | 15,686 | 20.23 | 37.70 | 94.30 |
| | 6 | 15,686 | 16.87 | 51.89 | 59.67 |
| | 7 | 15,686 | 16.59 | 36.27 | 112.67 |
| | 8 | 15,686 | 16.83 | 40.48 | 101.49 |
| no q, no category (broadest) | 1 | 47,064 | 26.99 | 43.73 | 104.06 |
| | 2 | 47,064 | 26.52 | 47.65 | 80.92 |
| | 3 | 47,064 | 25.83 | 44.33 | 107.45 |
| `item`, no category | 1 | 47,058 | 25.68 | 44.79 | 61.79 |
| | 2 | 47,058 | 25.81 | 48.27 | 64.80 |
| | 3 | 47,058 | 25.76 | 46.19 | 50.75 |

Deepest allowed page (same method as the script, `q` and `category` empty, `size=20`; a throwaway
copy of the script with only the page number changed):

| Page | Run | First id | p50 ms | p95 ms | max ms |
|---|---|---|---|---|---|
| 1000 (skip 20,000) | 1 | P021244 | 42.60 | 63.81 | 98.30 |
| | 2 | P021244 | 36.50 | 50.22 | 53.94 |
| 100 (skip 2,000) | 1 | P002119 | 26.75 | 48.59 | 179.74 |

**Against the goal (warmed p95 ≤ 200 ms):** 13 of the 14 page-0 runs met it, with p95 between 36 and
146 ms. Run 2 of the default query did not (p95 231 ms, max 685 ms). Runs 1 and 2 were the first
runs of the session. They ran while the machine had little free memory (about 0.7 GB of 7.9 GB) and
the catalog JVM had served little traffic. The likely causes are JIT warm-up beyond the script's
5 warm-up requests and host memory pressure, but I did not prove which one. The same query settled
at a p95 of 36–62 ms in the six later runs, and the Mongo side of the query takes about 0 ms (next
section), so the outliers are not caused by the query plan.

The broad queries have a higher p50 (about 26 ms against about 17 ms) because their `count` walks
about 47,000 index keys instead of about 15,700 (see "Count cost").

### Windows localhost pitfall
With the script's default URLs (`http://localhost:8081`, `http://localhost:8082`) the same default
query measured p50 2,047 ms, p95 2,070 ms and max 2,083 ms. Windows resolves `localhost` to IPv6
`::1` first, Compose publishes the ports on `127.0.0.1` only, and every new connection waits about
2 s before falling back to IPv4. The script opens a new connection per request, so every request
pays that delay. Using `127.0.0.1` removes it. This is a client-side artefact, not application
latency.

## Query plans
`explain("executionStats")` of the exact filter, sort, skip, limit and projection that
`CatalogService.pageQuery` sends. The prefix is a range (`$gte` prefix, `$lt` upper bound), never a
regular expression. Timings are from the 2nd and 3rd runs; the very first explain after starting
mongosh took 115 ms for the benchmark query because the pages were not cached yet.

| Query | Winning plan | Index | Keys examined | Docs examined | Returned | Time ms |
|---|---|---|---|---|---|---|
| `Item 0`, TOOLS, page 0 | IXSCAN → FETCH → PROJECTION → LIMIT | `active_category_nameKey_id` | 20 | 20 | 20 | 0 |
| no q, no category, page 0 | IXSCAN → FETCH → PROJECTION → LIMIT | `active_nameKey_id` | 20 | 20 | 20 | 0–1 |
| `alpha`, TOOLS (A3) | IXSCAN → FETCH → PROJECTION → LIMIT | `active_category_nameKey_id` | 3 | 3 | 3 | 0 |
| no q, page 100 (skip 2,000) | IXSCAN → SKIP → FETCH → PROJECTION → LIMIT | `active_nameKey_id` | 2,020 | 20 | 20 | 4–6 |
| no q, page 1000 (skip 20,000) | IXSCAN → SKIP → FETCH → PROJECTION → LIMIT | `active_nameKey_id` | 20,020 | 20 | 20 | 30–40 |
| count, `Item 0`, TOOLS | COUNT_SCAN → COUNT | `active_category_nameKey_id` | 15,687 | 0 | total 15,686 | 4 |
| count, no q, no category | COUNT_SCAN → COUNT | `active_nameKey_id` | 47,065 | 0 | total 47,064 | 13–14 |

In every case there is no `COLLSCAN` and no in-memory `SORT` stage. Documents come out of the index
already in `nameKey, _id` order. For page 0, MongoDB reads exactly the 20 index keys and 20
documents it returns. `SKIP` sits directly on the index scan, so skipped entries cost index keys
only; documents are fetched just for the returned page. `count` is a `COUNT_SCAN` and reads no
documents. MongoDB considered one other plan for each query and rejected it.

To reproduce the benchmark-query plan in mongosh (`docker compose exec mongo mongosh catalog`):
```javascript
db.products.find({active: true, category: "TOOLS", nameKey: {$gte: "item 0", $lt: "item 1"}},
                 {name: 1, category: 1, priceCents: 1})
  .sort({nameKey: 1, _id: 1}).limit(20).explain("executionStats")
```
The template's example uses `nameKey: /^item 0/`. An anchored, case-sensitive regex with no special
characters gives the same plan here (20 keys, 20 docs). The service still never builds a regex: user
input such as `.*` or `A+B` would turn into a pattern, which the spec forbids.

## Index choices
| Index | Serves | Why this field order | Cost |
|---|---|---|---|
| `{active:1, nameKey:1, _id:1}` | searches without a category (with or without `q`), and their count | Equality on `active` first, then `nameKey` as the range and sort field, then `_id` as the sort tie-breaker. Index order equals the requested sort order, so there is no SORT stage and LIMIT stops after 20 keys | One more index to update on each write. The catalog is read-heavy, and `active` changes only on hide/unhide |
| `{active:1, category:1, nameKey:1, _id:1}` | searches with a category, and their count | Both equality fields come before the range/sort field. If `category` came after `nameKey`, a category search would scan every active product with the prefix and filter out the other categories | Same write cost. Partly overlaps with the first index, but the first one cannot serve the category equality without scanning other categories |

Alternatives considered:
- **A single `{nameKey:1, _id:1}` index.** It would need `active` and `category` checked on fetched
  documents, so docs examined would grow with the number of hidden or other-category products
  before 20 matches are found.
- **A partial index with `{active: true}` as its filter.** This would make the index smaller
  (hidden products are left out). It was not used, to keep the indexes simple and because hidden
  products are only about 6% of the data.
- **Atlas Search or text indexes.** Not needed: the spec asks only for literal prefix matching.

## Count cost
The spec requires an exact `total`. With the indexes above, `count` is a `COUNT_SCAN` that reads one
index key per matching product and no documents, so its cost grows with the number of matches:
about 4 ms for 15,686 matches and about 13 ms for 47,064 matches (MongoDB time). That is the main
reason broad queries have a higher p50 than the narrower default query. For this catalog size the
cost is acceptable. With millions of matches, the options would be:
- an estimated count for broad queries;
- caching counts per (q, category) for a short time;
- returning "more than N" past a cap.

Each of these changes the contract, so none is implemented.

## Skip and deep pagination
The page is applied with `skip(page × size)` and `limit(size)` in MongoDB. Skipped entries are
read as index keys and thrown away (20,020 keys for page 1000), so a deep page costs more than
page 0. MongoDB time is 30–40 ms, and the end-to-end p50 is about 37–43 ms against about 26 ms for
page 0. The spec caps `page` at 1000 and `size` at 100, so the worst case is bounded: at most
100,100 index keys (page 1000 × size 100), and far fewer with only 47,064 active products.

A deep-page alternative that keeps a constant cost is keyset (cursor) pagination. Instead of a page
number, the client sends the last `(nameKey, _id)` it saw, and the query becomes
`{..., $or: [{nameKey: {$gt: k}}, {nameKey: k, _id: {$gt: id}}]}` with the same sort and
`limit(size)`. That reads only `size` keys at any depth. It cannot jump to an arbitrary page
number, and it would change the API contract (`page` and `totalPages`), so it is not implemented.

## Before / after
This is a greenfield build. The starter endpoint returned 501, so there is no working baseline to
compare against, and no repair-track before/after numbers. Correctness was fixed before measuring:
the benchmark's own checks (20 items, stable total) passed in every run, and the integration tests
assert the same plans (`QueryPlanIntegrationTest`: IXSCAN, no COLLSCAN or SORT, docs examined at most
the page size, keys examined at most skip + size + 1).

## Limitations
- One laptop with limited free memory and other applications running; numbers will differ on other
  machines. The spec treats p95 as a diagnostic goal, not a hardware-independent gate.
- 60 sequential requests from one client do not measure behaviour under concurrent load.
- Run-to-run variation is visible (default-query p95 from 36 to 231 ms). Root cause of the two
  slow early runs is not proven.
- The deep-page numbers come from a throwaway copy of the script with only the page parameter
  changed; that copy is not part of the repository.
