# Transport Management System

A Spring Boot REST backend for a transport (goods carrier) business. It records parties,
lorry receipts (LRs), trips (delivery memos) and routes. There is no UI in this repository.

Analysis date: 2026-11-23. This document describes the code as it is in the repository.
Nothing here has been compiled or run in the analysis environment (see
[Verification status](#12-verification-status)).

Contents:
1. [Tech stack](#1-tech-stack)
2. [Project structure](#2-project-structure)
3. [Domain model](#3-domain-model)
4. [Database](#4-database)
5. [API reference](#5-api-reference)
6. [How the main flows work](#6-how-the-main-flows-work)
7. [Cross-cutting behavior](#7-cross-cutting-behavior)
8. [Trip and route workflow](#8-trip-and-route-workflow)
9. [Configuration and running](#9-configuration-and-running)
10. [Findings and risks](#10-findings-and-risks)
11. [Suggested next steps](#11-suggested-next-steps)
12. [Verification status](#12-verification-status)

Related: [docs/TRIPS_AND_ROUTES_CHANGES.md](docs/TRIPS_AND_ROUTES_CHANGES.md) lists the
routes and trips change in detail.

---

## 1. Tech stack

| Item | Value |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.2 (`spring-boot-starter-webmvc`, `-data-jpa`, `-validation`) |
| Database | MySQL (`transport_db`), driver `mysql-connector-j` |
| ORM | Hibernate through Spring Data JPA, `ddl-auto: update` |
| Boilerplate | Lombok (`@Getter`, `@Setter`, `@Builder`, `@RequiredArgsConstructor`) |
| Build | Maven (`pom.xml`, `mvnw`) |
| Auth | None. Spring Security is not a dependency. |

## 2. Project structure

Base package: `com.tms` (folder names are capitalized, for example `Controller`, `ServiceImpl`).

```
src/main/java/com/tms
  Controller/    REST endpoints, one per resource
  Service/       Service interfaces (plus SecurityConfig, see 10.5)
  ServiceImpl/   Business logic, transactions, search specifications
  Repository/    Spring Data JPA repositories
  Entity/        JPA entities and enums
  DTO/           Request and response records (validation annotations on requests)
  Exception/     Custom exceptions and GlobalExceptionHandler
src/main/resources/application.yaml
src/test/java/com/tms/TrasportManagementSystemApplicationTests.java   (context-load test only)
transport_db_*.sql      MySQL dumps of each table, with sample data
transport_db_routes.sql Re-runnable script that adds routes and trip columns
docs/                   Change notes
```

Layering is the usual Controller -> Service -> Repository. Each controller takes a request
DTO, the service maps it to an entity and back to a response DTO. Entities are never
returned from controllers. Services are `@Transactional(readOnly = true)` at class level,
with `@Transactional` on write methods.

## 3. Domain model

| Entity | Table | Purpose |
|---|---|---|
| `Party` | `parties` | A business or person (name, address, optional GSTIN). Used as both consigner and consignee on an LR. |
| `LrMaster` | `lr_master` | One lorry receipt: goods, weight, charges, payment mode, parties, optional trip. |
| `LrSequence` | `lr_sequence` | One counter row per year, used to generate LR numbers. |
| `DeliveryMemo` | `delivery_memos` | A trip: date, driver, vehicle, route, status, departure and arrival dates. |
| `Route` | `routes` | An origin and destination pair. |
| `User` | `users` | A login record (username and hashed password). Not used for authentication yet. |
| `Consigner` | `consigners` | Standalone table and CRUD API. Not referenced by any LR (see 10.3). |
| `Consignee` | `consignees` | Standalone table and CRUD API. Not referenced by any LR (see 10.3). |

Enums:
- `PaymentMode`: `PAID`, `TO_PAY`, `TBB` (to be billed).
- `MemoStatus`: `PLANNED`, `IN_TRANSIT`, `COMPLETED`.

Relationships:

```
parties 1 --- * lr_master (consigner_id)
parties 1 --- * lr_master (consignee_id)
delivery_memos 1 --- * lr_master (memo_id, optional)
routes 1 --- * delivery_memos (route_id, optional)
lr_sequence: standalone counter, key = year
users, consigners, consignees: no relationships
```

An LR reaches its vehicle and route through its memo: `LR -> DeliveryMemo -> Route`.

## 4. Database

- Schema name: `transport_db`. Tables are created by Hibernate on startup (`ddl-auto: update`).
- The `transport_db_*.sql` files are `mysqldump` exports of each table. They contain the
  structure and a few sample rows (for example LRs `LR-2026-000001` onward, one memo, one user).
  `consigners` and `consignees` have no sample rows.
- `transport_db_routes.sql` adds the `routes` table and the new `delivery_memos` columns.
  It checks `information_schema` before every step, so it can be run more than once and
  after Hibernate has already created the same objects.

Indexes and constraints of note:
- `lr_master.lr_number` is unique.
- `users.username` is unique.
- `routes (origin, destination)` is unique.
- Foreign keys: `fk_lr_consigner`, `fk_lr_consignee` (to `parties`), `fk_lr_delivery_memo`,
  `fk_delivery_memos_route`.

## 5. API reference

All endpoints are under `/api`, send and receive JSON, and use zero-based pagination
(`?page=0&size=10&sort=field,asc`). List endpoints return a Spring `Page` object.

### Parties `/api/parties`
| Method | Path | Notes |
|---|---|---|
| POST | `/api/parties` | Body: `name`, `address`, optional `gstNumber`. GSTIN is checked against the 15-character pattern and upper-cased. |
| PUT | `/api/parties/{partyId}` | Full update. |
| GET | `/api/parties/{partyId}` | |
| GET | `/api/parties?name=&gstNumber=` | Partial, case-insensitive match. Default sort `partyId`. |
| DELETE | `/api/parties/{partyId}` | |

### Lorry receipts `/api/lrs`
| Method | Path | Notes |
|---|---|---|
| POST | `/api/lrs` | See 6.1. Returns 201 with the generated `lrNumber`. |
| PUT | `/api/lrs/{id}` | Full update. The LR number does not change. |
| GET | `/api/lrs/{id}` | |
| GET | `/api/lrs/number/{lrNumber}` | Case-insensitive. |
| GET | `/api/lrs?lrNumber=&consignerId=&consigneeId=&memoId=&paymentMode=&goodsDescription=&fromDate=&toDate=` | Default sort `lrDate` descending. Dates are `yyyy-MM-dd`. |
| DELETE | `/api/lrs/{id}` | |

LR request fields: `lrDate`, `consignerName`, `consigneeName`, `numberOfGoodsPackages` (at
least 1), `weight` (greater than 0, 3 decimals), `goodsDescription`, `labourCharge`,
`freight` (not negative, 2 decimals), `paymentMode`, optional `memoId`, optional `lrReceivedDate`.

LR response fields: `id`, `lrNumber`, `lrDate`, consigner and consignee id and name, the goods
and charge fields, `paymentMode`, `memoId`, `vehicleId`, `routeId`, `origin`, `destination`,
`lrReceivedDate`, `timeStamp`.

### Delivery memos (trips) `/api/delivery-memos`
| Method | Path | Notes |
|---|---|---|
| POST | `/api/delivery-memos` | Body: `memoDate`, `driverName`, `vehicleId`, optional `routeId`, `status`, `departureDate`, `arrivalDate`. Vehicle id is upper-cased. |
| PUT | `/api/delivery-memos/{memoId}` | Full update. An omitted `status` is left unchanged. |
| GET | `/api/delivery-memos/{memoId}` | |
| GET | `/api/delivery-memos?driverName=&vehicleId=&fromDate=&toDate=` | Default sort `memoDate` descending. |
| POST | `/api/delivery-memos/{memoId}/lrs` | Body `{"lrIds":[1,2,3]}`. Attaches existing LRs to the memo. |
| DELETE | `/api/delivery-memos/{memoId}` | Fails with 409 while LRs reference the memo. |

Memo response: `memoId`, `memoDate`, `driverName`, `vehicleId`, `routeId`, `origin`,
`destination`, `status`, `departureDate`, `arrivalDate`, `lrCount`, timestamps.

### Routes `/api/routes`
| Method | Path | Notes |
|---|---|---|
| POST | `/api/routes` | Body: `origin`, `destination`, optional `distanceKm`, optional `active` (default true). |
| PUT | `/api/routes/{routeId}` | |
| GET | `/api/routes/{routeId}` | |
| GET | `/api/routes?origin=&destination=&active=` | Default sort `origin`. |
| DELETE | `/api/routes/{routeId}` | 409 if memos use it. Set `active` to false instead. |

### Users `/api/users`
| Method | Path | Notes |
|---|---|---|
| POST | `/api/users` | Body: `username` (3 to 80 characters), `password` (6 to 100 characters). |
| GET | `/api/users/{id}` | |
| GET | `/api/users?username=` | |
| DELETE | `/api/users/{id}` | |

There is no login endpoint and no update endpoint.

### Consigners `/api/consigners` and consignees `/api/consignees`
Standard CRUD (create, update, get by id, search by `name` and `gstNumber`, delete) on the
separate `consigners` and `consignees` tables. LRs do not use these tables.

## 6. How the main flows work

### 6.1 Creating an LR (`LrMasterServiceImpl.createLr`)
1. Validate the request body (Bean Validation on `LrCreateRequest`).
2. Check that the consigner and consignee names differ (case-insensitive), and that
   `lrReceivedDate` is not before `lrDate`.
3. Look up the consigner and consignee in `parties` by name, ignoring case. No match gives
   404. More than one match gives 400. If both resolve to the same party, 400.
4. If `memoId` is given, load the memo (404 if missing).
5. Generate the LR number (6.2).
6. Save and return the response, which includes the memo's vehicle and route when present.

### 6.2 LR number generation
Format: `LR-<year>-<6-digit counter>`, for example `LR-2026-000007`. The year is the year of
`lrDate`, so each year has its own counter. The service loads the year's `lr_sequence` row
with a pessimistic write lock, adds 1, and saves it in the same transaction as the LR. This
keeps numbers unique and gap-free under concurrent requests. When no row exists for a year,
the service creates it.

### 6.3 Trips and routes
A delivery memo is a trip. LRs join a trip through `memoId`, set on the LR itself or in bulk
through `POST /api/delivery-memos/{memoId}/lrs`. The trip carries the vehicle, driver, route
and status. See section 8.

### 6.4 Search
List endpoints build a JPA `Specification` from the optional query parameters and return a
page. Text filters use case-insensitive `LIKE '%value%'`. The LR search loads parties, memo
and route in one query through an entity graph.

## 7. Cross-cutting behavior

### Validation
Request records use Bean Validation. Failures return 400 with a `fieldErrors` map.

### Error format (`GlobalExceptionHandler`)
Every error returns `ApiErrorResponse`: `status`, `error`, `message`, `path`, `timestamp`,
`fieldErrors`.

| Exception | HTTP status |
|---|---|
| `ResourceNotFoundException` | 404 |
| `DuplicateResourceException`, `DataIntegrityViolationException` | 409 |
| `IllegalArgumentException` | 400 |
| `MethodArgumentNotValidException`, unreadable JSON, bad parameter type | 400 |
| Any other exception | 500, message "An unexpected error occurred" |

Services are not consistent about which exception means "not found". LR, route and memo
attach use `ResourceNotFoundException` (404). Party, memo, and user lookups throw
`IllegalArgumentException`, so a missing id returns 400 there.

### Transactions
Reads run in read-only transactions. `open-in-view` is false, so all lazy data is mapped to
DTOs inside the service.

### Passwords
Passwords are hashed with unsalted SHA-256 through `SecurityConfig.PasswordHasher`.

## 8. Trip and route workflow

A delivery memo is a trip. It has a driver, a vehicle, an optional route, a status
(`PLANNED`, `IN_TRANSIT`, `COMPLETED`) and optional departure and arrival dates. An LR belongs
to a trip through `memoId` and gets its route from that memo.

1. Create a route (once per origin and destination pair):

   `POST /api/routes`
   ```json
   { "origin": "Mumbai", "destination": "Pune", "distanceKm": 150 }
   ```

2. Create a trip (delivery memo) on that route:

   `POST /api/delivery-memos`
   ```json
   {
     "memoDate": "2026-11-23",
     "driverName": "Suresh Kale",
     "vehicleId": "MH14EM4412",
     "routeId": 1,
     "departureDate": "2026-11-23"
   }
   ```

3. Add LRs to the trip, either way:
   - Set `memoId` when creating the LR (`POST /api/lrs`).
   - Attach existing LRs in bulk: `POST /api/delivery-memos/{memoId}/lrs` with
     `{ "lrIds": [1, 2, 3] }`.

4. Update the trip status with `PUT /api/delivery-memos/{memoId}` (send the full body with the new `status`).

Rules: arrival cannot be before departure; a memo cannot use an inactive route; duplicate
origin and destination pairs return 409.

## 9. Configuration and running

`src/main/resources/application.yaml`:
- MySQL at `localhost:3306/transport_db`, user `root`, password `root`.
- `ddl-auto: update`, `show-sql: true`, `open-in-view: false`.
- Server port 8080.

To run locally:
1. Start MySQL and create the database: `CREATE DATABASE transport_db;`
2. Optionally load the table dumps (`transport_db_*.sql`) for sample data. If you load a
   dump of an older `delivery_memos`, run `transport_db_routes.sql` afterwards.
3. Run `./mvnw spring-boot:run` (needs Java 17 or newer and access to Maven Central).
4. Call the API at `http://localhost:8080/api/...`.

The only test, `TrasportManagementSystemApplicationTests.contextLoads`, starts the full
context and therefore needs the MySQL database to be running.

## 10. Findings and risks

Ordered by impact.

1. **No authentication or authorization.** Every endpoint is open, including `/api/users`.
   The `users` table is only a data store. There is no login, token or session.
2. **Password hashing is weak.** Unsalted SHA-256 is fast to brute-force, and equal passwords
   give equal hashes. Use BCrypt or Argon2 (Spring Security `PasswordEncoder`).
3. **Consigner and consignee tables are unused by LRs.** LRs reference `parties` for both
   roles. The `/api/consigners` and `/api/consignees` APIs and tables are separate, empty in
   the sample data, and not connected to anything. Two parallel ways to model the same thing
   will confuse users. Pick one and remove the other.
4. **LR search by `consigneeId` is likely broken.** In `LrMasterServiceImpl.searchLrs` the
   consignee filter reads attribute `"id"`, but `Party` names its key `partyId`. The consigner
   filter uses `partyId` correctly. Expect a runtime error when `consigneeId` is passed.
   The fix is to change `"id"` to `"partyId"`.
5. **Hard-coded database credentials** (`root` / `root`) in `application.yaml`. Move them to
   environment variables and use a non-root database user.
6. **`ddl-auto: update` is used for schema changes.** It cannot rename or drop columns and
   gives no migration history. Move to Flyway or Liquibase before production use.
7. **Inconsistent error semantics.** Missing party, memo and user ids return 400, while LR
   and route lookups return 404 (see section 7).
8. **LR parties are chosen by name.** Two parties with the same name make LR creation fail
   with 400, and a renamed party breaks old requests. Accepting `partyId` would be safer.
9. **Attaching an LR to a memo silently moves it** if it already belongs to another memo.
10. **`lrCount` on memo responses costs one query per memo** in list results.
11. **No state rules for memo status.** Any status can be set from any other.
12. **Minor code hygiene.** `ApiErrorResponse` exists in both `DTO` and `Exception` (only the
    `Exception` one is used). `SecurityConfig` sits in the `Service` package and is not
    Spring Security. `UserRepository` has an unused import. `findPartyByIdOrThrow` in
    `LrMasterServiceImpl` is unused. Package names are capitalized.
13. **Thin tests.** Only a context-load test exists. There are no unit or API tests.
14. **First LR of a year can race.** Two simultaneous requests that both find no
    `lr_sequence` row for a new year can collide on the primary key, and one fails with 409.
    A retry succeeds.

## 11. Suggested next steps

1. Fix the `consigneeId` search bug (one-line change).
2. Add Spring Security with BCrypt and a login flow, then protect `/api` endpoints.
3. Decide between `parties` and the separate consigner and consignee tables, and remove the unused one.
4. Move database settings to environment variables and add Flyway migrations.
5. Make not-found handling consistent (use `ResourceNotFoundException` everywhere).
6. Accept `partyId` on LR create and update, keeping names as an optional fallback.
7. Add service and controller tests, with an H2 or Testcontainers database.
8. Optional: status transition rules for memos, and driver and vehicle master tables.

## 12. Verification status

- This analysis comes from reading the source and the SQL dumps.
- The code was not compiled or run. The analysis environment could not download the Spring
  Boot 4.1.2 dependencies. Run `./mvnw clean compile` and `./mvnw test` locally.
- Finding 4 is based on reading the code and has not been reproduced at runtime.
- The routes and trips changes (section 8) were added in this session and are the least tested part.
