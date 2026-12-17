# Trips and Routes: Analysis and Changes

Date: 2026-11-23

## 1. Analysis (before the change)

- `LrMaster` has an optional `memo_id` foreign key to `DeliveryMemo`. Many LRs can share one memo.
- `DeliveryMemo` held only `memoDate`, `driverName` and `vehicleId`. It had no route, status or trip dates.
- Adding an LR to a trip meant creating the memo first and sending its `memoId` in `LrCreateRequest`.

Gaps found:
- No route data (origin and destination) for a trip.
- No trip status, so planned, in-transit and closed trips could not be told apart.
- LRs could only be linked to a memo one at a time, while creating or updating each LR.

Decision: keep the delivery memo as the trip and add a `routes` table. A separate `trips` table
would repeat what the memo already is. Add one later only if you need multi-stop trips or
separate driver and vehicle master tables.

## 2. Data model

```
routes (route_id PK, origin, destination, distance_km, active, created_at, updated_at)
        UNIQUE (origin, destination)
            ^
            | route_id (FK, nullable)
delivery_memos (memo_id PK, memo_date, driver_name, vehicle_id,
                route_id, status, departure_date, arrival_date, created_at, updated_at)
            ^
            | memo_id (FK, nullable)
lr_master (...)
```

New columns on `delivery_memos`:

| Column | Type | Notes |
|---|---|---|
| `route_id` | bigint, nullable | FK `fk_delivery_memos_route`, index `idx_delivery_memos_route_id` |
| `status` | varchar(20), not null, default `PLANNED` | `PLANNED`, `IN_TRANSIT`, `COMPLETED`; index `idx_delivery_memos_status` |
| `departure_date` | date, nullable | |
| `arrival_date` | date, nullable | |

`route_id` is optional so existing memos stay valid.

## 3. Code changes

New files:
- `Entity/Route.java`, `Entity/MemoStatus.java`
- `Repository/RouteRepository.java`
- `Service/RouteService.java`, `ServiceImpl/RouteServiceImpl.java`
- `Controller/RouteController.java` (`/api/routes`)
- `DTO/RouteRequest.java`, `DTO/RouteResponse.java`, `DTO/MemoAttachLrRequest.java`

Modified files:
- `Entity/DeliveryMemo.java`: added `route`, `status`, `departureDate`, `arrivalDate` and two indexes.
- `DTO/DeliveryMemoRequest.java`: added `routeId`, `status`, `departureDate`, `arrivalDate`.
- `DTO/DeliveryMemoResponse.java`: added `routeId`, `origin`, `destination`, `status`, dates and `lrCount`.
- `ServiceImpl/DeliveryMemoServiceImpl.java`: route lookup, date validation, and `attachLrs`.
- `Service/DeliveryMemoService.java`: added `attachLrs`.
- `Controller/DeliveryMemoController.java`: added `POST /{memoId}/lrs`.
- `DTO/LrResponse.java`, `ServiceImpl/LrMasterServiceImpl.java`: LR response now returns `routeId`, `origin`, `destination`.
- `Repository/LrMasterRepository.java`: entity graph also loads `deliveryMemo.route`; added `countByDeliveryMemo_MemoId`.

Rules enforced:
- Arrival date cannot be before departure date (400).
- A memo cannot use an inactive route (400).
- Unknown route or LR ids return 404.
- Duplicate origin and destination pair returns 409.
- Deleting a route that memos use returns 409. Mark it inactive instead.
- Memo status defaults to `PLANNED` when not sent on create. On update, an omitted status is left unchanged.

## 4. API summary

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/routes` | Create route |
| PUT | `/api/routes/{routeId}` | Update route |
| GET | `/api/routes/{routeId}` | Get route |
| GET | `/api/routes?origin=&destination=&active=` | Search routes |
| DELETE | `/api/routes/{routeId}` | Delete route |
| POST | `/api/delivery-memos` | Create trip (accepts `routeId`, `status`, dates) |
| PUT | `/api/delivery-memos/{memoId}` | Update trip, including status |
| POST | `/api/delivery-memos/{memoId}/lrs` | Attach existing LRs: `{"lrIds":[1,2,3]}` |

## 5. Workflow

1. `POST /api/routes` with `{"origin":"Mumbai","destination":"Pune"}`.
2. `POST /api/delivery-memos` with date, driver, vehicle and `routeId`.
3. Create LRs with that `memoId` (`POST /api/lrs`), or attach existing ones through the new endpoint.
4. `PUT /api/delivery-memos/{memoId}` with a new `status` as the trip progresses.

## 6. Database

`transport_db_routes.sql` creates `routes` and alters `delivery_memos`. It checks
`information_schema` before each step, so it is safe to re-run, including after Hibernate
(`ddl-auto: update`) has already created the same objects.

## 7. Known limitations and open items

- Not compiled or run. The build environment could not resolve the Spring Boot 4.1.2 dependencies. Run `mvn compile` and test the endpoints locally.
- Attaching an LR that already belongs to another memo moves it to the new memo without warning.
- `lrCount` runs one count query per memo, so a memo list page issues one extra query per row. Replace it with a grouped query if lists get large.
- Memo `status` changes are not checked for valid order (for example `COMPLETED` back to `PLANNED`).
- Driver and vehicle are still free text on each memo.
- A memo cannot be deleted while LRs reference it (409 from the foreign key).
