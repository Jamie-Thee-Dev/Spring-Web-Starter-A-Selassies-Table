# API test plan: Selassie's Table

This plan covers the black-box test suite in `api-tests/`. The suite calls the running API over
HTTP and never changes the API's code. It was written after starting the API and reading
`docs/openapi.yaml`, and committed before the first test.

## Scope

| Resource | Endpoints in scope | Methods |
| --- | --- | --- |
| Tables | `/api/tables`, `/api/tables/{id}` | GET, POST, PUT, DELETE |
| Reservations | `/api/reservations`, `/api/reservations/{id}` | GET, POST, PUT, DELETE |
| Bookings | `/api/bookings`, `/api/bookings/{id}`, `/api/bookings/{id}/cancellation`, `/api/bookings/{id}/history` | GET, POST |
| Availability | `/api/availability` | GET |

Bookings have no PUT or DELETE by design: a booking is never overwritten or removed, it is
cancelled. The retry-safety and table-conflict guarantees belong to `POST /api/bookings`.
The older `POST /api/reservations` has neither guarantee (see "Known findings").

Out of scope: load and performance, security (the API has no authentication), and the
Swagger UI page.

## Tools

| Tool | Version | Used for |
| --- | --- | --- |
| Postman | any recent | Exploring the API by hand. Collection in `api-tests/postman/` |
| Java | 21 | Language of the suite |
| Maven | 3.9 | Build and dependency pinning |
| JUnit Jupiter | 5.14.5 | Test runner |
| REST Assured | 5.5.7 | HTTP calls and assertions |
| OpenAPI request validator (Atlassian) | 3.0.0 | Checks every response against `docs/openapi.yaml` |
| Allure | 2.35.6 (Java), 2.46.2 (report) | Report with every request and response attached |
| Docker | `maven:3.9.13-eclipse-temurin-21` image | Runs the suite in a container |
| GitHub Actions | | Runs everything on every push |

## Environment

The suite needs the API running. Locally:

```bash
mvn spring-boot:run                       # in the repository root, starts the API on :8080
cd api-tests && mvn test                  # runs the suite
mvn allure:serve                          # opens the report
```

`API_BASE_URL` (default `http://localhost:8080`) points the suite at another server.
`CONTRACT_SPEC` (default `../docs/openapi.yaml`) points it at the spec.

In the pipeline, GitHub Actions builds the API, starts it, waits until `/v3/api-docs`
answers, then runs the suite in Docker and uploads the Allure report.

## Test data and independence

The API keeps data in memory and seeds four tables and two reservations. Tests never change
or delete that seed data. Each test that needs a table creates its own through
`POST /api/tables`, so no two tests compete for the same table and slot, and tests can run
in any order. Each booking uses a fresh `Idempotency-Key` (a random UUID). Dates are in 2099
so the "no past dates" rule never trips. The suite runs tests one at a time.

## How responses are checked

Every response passes through the OpenAPI validator, which fails the test if a documented
response has the wrong field types, an unknown enum value, or the wrong content type. The
validator allows extra fields, so a new field added later (for example by the waitlist)
does not fail anything.

The spec has gaps for the older endpoints (see "Known findings"). So each test also checks,
explicitly:

- the status code
- the headers that matter: `Location` on every create, `Idempotent-Replayed` on a replay,
  and JSON content type
- the body values: each field the test sent comes back with the same value, and generated
  fields such as `id` and `status` are present and correct
- for errors: the `ApiError` shape, meaning `timestamp`, `status`, `error`, `message` and
  `fields`, with the expected entries in `fields`

## Scenarios

Each row names the test that covers it and the bug that would make it fail.

### Tables (`TableApiTest`)

| ID | Test | Expected | Fails if |
| --- | --- | --- | --- |
| T1 | `listsTables` | 200, array with the seeded table T1 and all contract fields | Listing breaks or a field is renamed |
| T2 | `getsATable` | 200, same values as created | Lookup by id returns the wrong table |
| T3 | `createsATable` | 201, `Location` ends `/api/tables/{id}`, body echoes request | Status, header or body changes |
| T4 | `updatesATable` | 200, same id, new values | Update creates a new table or drops a field |
| T5 | `deletesATable` | 204 with empty body, then GET gives 404 | Delete leaves the table behind |
| T6 | `rejectsAnInvalidTable` | 400 `ApiError`, `fields.label` and `fields.seats` | Validation is skipped |
| T7 | `returns404ForAnUnknownTable` | 404 `ApiError` | Unknown id gives 200 or 500 |
| T8 | `returns404WhenUpdatingAnUnknownTable` | 404 `ApiError` | PUT creates a table under any id |
| T9 | `returns404WhenDeletingAnUnknownTable` | 404 `ApiError` | DELETE of nothing reports success |
| T10 | `rejectsANonNumericTableId` | 400 `ApiError`, `fields.id` | Bad id gives 500 |
| T11 | `rejectsMalformedJson` | 400 `ApiError` | Broken JSON gives 500 |

### Reservations (`ReservationApiTest`)

| ID | Test | Expected | Fails if |
| --- | --- | --- | --- |
| R1 | `listsReservations` | 200, array, every item has the contract fields | Listing breaks |
| R2 | `filtersReservationsByDate` | 200, only reservations on that date, including the new one | Filter ignored or wrong |
| R3 | `createsAReservation` | 201, `Location`, body echoes request | Status, header or body changes |
| R4 | `getsAReservation` | 200, same values | Wrong reservation returned |
| R5 | `updatesAReservation` | 200, same id, new party size | Update makes a copy |
| R6 | `deletesAReservation` | 204, then GET gives 404 | Delete does nothing |
| R7 | `rejectsAnInvalidReservation` | 400 `ApiError`, `fields.date`, `fields.partySize` | Validation is skipped |
| R8 | `returns404WhenReservingAnUnknownTable` | 404 `ApiError` | Reservation for a missing table is stored |
| R9 | `returns404ForAnUnknownReservation` | 404 `ApiError` | Unknown id gives 200 or 500 |
| R10 | `returns404WhenUpdatingAnUnknownReservation` | 404 `ApiError` | PUT creates under any id |
| R11 | `returns404WhenDeletingAnUnknownReservation` | 404 `ApiError` | DELETE of nothing reports success |
| R12 | `rejectsAnInvalidDateFilter` | 400 `ApiError`, `fields.date` | Bad filter gives 500 |

### Bookings (`BookingApiTest`)

| ID | Test | Expected | Fails if |
| --- | --- | --- | --- |
| B1 | `createsABooking` | 201, `Location` ends `/api/bookings/{id}`, body echoes request, status `CONFIRMED` | Create contract changes |
| B2 | `retryWithTheSameKeyReturnsTheOriginalBooking` | 200, `Idempotent-Replayed: true`, same id and `Location` | A retry is treated as a new booking |
| B3 | `retryWithTheSameKeyCreatesNoSecondBooking` | History still has one event, and no booking exists with the next id | A retry stores a duplicate |
| B4 | `rejectsTheSameKeyWithADifferentBody` | 422 `ApiError` | A reused key silently returns or overwrites another booking |
| B5 | `rejectsABookingForATakenSlot` | 409 `ApiError` for a second party, different key, same table and time | A table can be double-booked |
| B6 | `acceptsABookingTwoHoursLater` | 201 | The sitting rule blocks too much |
| B7 | `rejectsASlotHeldByAReservation` | 409 `ApiError` | Bookings ignore older reservations |
| B8 | `returns404WhenBookingAnUnknownTable` | 404 `ApiError` | Missing table is accepted |
| B9 | `rejectsAPartyTooLargeForTheTable` | 400 `ApiError`, `fields.partySize` | Capacity check is skipped |
| B10 | `rejectsAMissingIdempotencyKey` | 400 `ApiError`, `fields['Idempotency-Key']` | Create runs without a key, losing retry safety |
| B11 | `rejectsABlankIdempotencyKey` | 400 `ApiError`, `fields['Idempotency-Key']` | A blank key is accepted |
| B12 | `rejectsAnInvalidBooking` | 400 `ApiError` with field detail | Validation is skipped |
| B13 | `rejectsADateInThePast` | 400 `ApiError`, `fields.date` | Past bookings are stored |
| B14 | `getsABooking` | 200, same values | Wrong booking returned |
| B15 | `returns404ForAnUnknownBooking` | 404 `ApiError` | Unknown id gives 200 or 500 |
| B16 | `cancelsABooking` | 200, status `CANCELLED`, still readable | Cancel deletes the booking |
| B17 | `cancellingTwiceIsSafe` | 200 both times, history has two events | A repeated cancel adds events or fails |
| B18 | `cancellingFreesTheSlot` | A new booking for the slot gets 201 | Cancelled bookings still hold the table |
| B19 | `returns404WhenCancellingAnUnknownBooking` | 404 `ApiError` | Cancel of nothing reports success |
| B20 | `historyListsCreationThenCancellation` | 200, `CREATED` then `CANCELLED`, each with a time | History is lost or out of order |
| B21 | `returns404ForTheHistoryOfAnUnknownBooking` | 404 `ApiError` | Unknown id gives 200 or 500 |

### Availability (`AvailabilityApiTest`)

| ID | Test | Expected | Fails if |
| --- | --- | --- | --- |
| A1 | `listsAFreeTableThatFits` | 200, includes a fresh table big enough | Free tables are missing |
| A2 | `leavesOutABookedTable` | 200, excludes a table booked for an overlapping time | Lookup offers a taken table |
| A3 | `leavesOutATableTooSmall` | 200, excludes a table with too few seats | Capacity ignored |
| A4 | `rejectsMissingParameters` | 400 `ApiError`, `fields.date`, `fields.time`, `fields.partySize` | Missing input gives 500 |
| A5 | `rejectsAPartySizeBelowOne` | 400 `ApiError`, `fields.partySize` | Party of 0 accepted |
| A6 | `rejectsATimeThatIsNotHoursAndMinutes` | 400 `ApiError`, `fields.time` | Bad time gives 500 |

### Concurrent requests (`BookingRaceTest`)

| ID | Test | Expected | Fails if |
| --- | --- | --- | --- |
| X1 | `simultaneousRetriesCreateOneBooking` | 10 copies of one request sent at once: one 201, nine 200, all the same id | Two copies in flight both create a booking |
| X2 | `simultaneousBookingsForOneSlotLetOneThrough` | 10 different keys for one slot sent at once: one 201, nine 409 | Two parties get the same table at the same time |

## The two guarantees

Retry safety is proved by B2 and B3, with X1 covering copies that arrive together. B2 sends
the same request twice with one key and checks the second answer is a 200 replay of the first
booking. B3 checks that after the retry the booking still has one history event and no second
booking exists.

Double-booking is rejected in B5, with X2 covering parties that arrive together. B5 books a
table, then books the same table and time with a new key and expects 409 with the `ApiError`
shape.

## Known findings before testing

From reading the spec and the API:

1. `POST /api/tables` and `POST /api/reservations` are documented as 200 but return 201.
2. The DELETE endpoints are documented as 200 but return 204.
3. The 400 and 404 errors of the tables and reservations endpoints are not documented.
4. No response schema in the spec marks any field as required, so the spec alone cannot catch
   a missing field. The explicit body assertions cover that.
5. `POST /api/reservations` has no idempotency key and no conflict check. Sending it twice
   stores two reservations, and two reservations can hold one table at one time. The suite
   does not assert this, because a passing test would lock in a defect. The Postman
   collection has a request that shows it.

## Pass criteria

A run passes when every test passes. Any failure fails the pipeline. The Allure report from
each run is kept as a pipeline artifact for 30 days.
