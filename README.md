# Selassie's Table: Reservations API

The layered Spring Boot API (Spring Boot 4.1, JDK 21) that Selassie's Table's booking app
uses, extended with a retry-safe booking feature. Data is held in memory.

Where to find each part of the submission:

| What | Where |
| --- | --- |
| API design note (written before any code) | [DESIGN.md](DESIGN.md) |
| Design rationale, improvement, test note | this file |
| OpenAPI spec | `docs/openapi.yaml`, or live at `/v3/api-docs` and `/swagger-ui.html` |
| Test run of the untouched starter | `docs/baseline-test-run.txt` |

## Running it

Needs JDK 21 or later and Maven.

```bash
mvn spring-boot:run      # starts the API on http://localhost:8080
mvn test                 # runs all tests
```

To refresh `docs/openapi.yaml` after changing an endpoint, start the app and run
`curl -s localhost:8080/v3/api-docs.yaml -o docs/openapi.yaml`.

## Endpoints

The existing endpoints behave as before:

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/tables` | List the tables |
| GET | `/api/tables/{id}` | Fetch one table |
| POST | `/api/tables` | Add a table |
| PUT | `/api/tables/{id}` | Change a table |
| DELETE | `/api/tables/{id}` | Remove a table |
| GET | `/api/reservations` | List reservations (optional `?date=YYYY-MM-DD`) |
| GET | `/api/reservations/{id}` | Fetch one reservation |
| POST | `/api/reservations` | Make a reservation |
| PUT | `/api/reservations/{id}` | Change a reservation |
| DELETE | `/api/reservations/{id}` | Cancel a reservation |

New:

| Method | Path | What it does |
| --- | --- | --- |
| POST | `/api/bookings` | Book a table. Needs an `Idempotency-Key` header |
| GET | `/api/bookings/{id}` | Fetch one booking |
| POST | `/api/bookings/{id}/cancellation` | Cancel a booking (it is kept, with status `CANCELLED`) |
| GET | `/api/bookings/{id}/history` | Every event for a booking, oldest first |
| GET | `/api/availability?date=&time=&partySize=` | Tables that fit the party and are free |

Example:

```bash
curl -i -X POST localhost:8080/api/bookings \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: yaa-booking-attempt-1' \
  -d '{"tableId":3,"date":"2099-06-01","time":"19:30","partySize":3,
       "guestName":"Yaa Boateng","phone":"0209988776"}'
```

Sending the same command again returns `200` with the same booking and the header
`Idempotent-Replayed: true`. Changing only the key returns `409`, because the table is taken.

## Design rationale

### Keeping create safe under retry

The client creates one key (a UUID) per booking attempt and sends it on every retry of that
attempt. The service stores the key on the booking. Before creating anything it looks the key
up. If a booking already has that key and the same details, the service returns that booking
and stores nothing. If the key matches but the details differ, the client has reused a key by
mistake, and the service refuses with 422.

I picked a client key over matching on the booking's own fields (same table, time and phone).
The server cannot tell a retry from a diner who books the same thing twice on purpose, and the
key makes the intent explicit. The slot check still runs on every new key, so two different
keys can never double-book one table.

A retry often arrives while the first request is still running, because that is when the app
times out. `BookingService.create` is `synchronized`, so looking up the key, checking the slot
and saving happen for one request at a time. The second copy then finds the key and replays.
`BookingServiceConcurrencyTest` fires 20 copies at once to check this. When I removed
`synchronized`, both of its tests failed on three runs out of three.

The lock is enough here because the app runs as a single instance with an in-memory store. On a
database with several instances I would replace it with a unique constraint on the key and on
table plus slot, and turn the constraint violation into the same 200 or 409.

All of this lives in the service layer. The controller reads the header, calls the service,
and turns the result into 201 or 200.

### Status codes

- `201 Created` with `Location` when a booking was stored.
- `200 OK` on a replay. 201 means this request created something, and a replay creates
  nothing. The `Idempotent-Replayed` header lets the client tell the two apart without
  comparing bodies.
- `409 Conflict` when the table is held for an overlapping time. The request is valid but
  clashes with the current state of the table. The message does not say who holds it.
- `422 Unprocessable Content` when a key comes back with a different body. This follows the
  IETF Idempotency-Key draft and keeps a client bug apart from a taken table, which needs a
  different reaction from the app.
- `400 Bad Request` with a `fields` map for invalid input: missing or blank key, bad body,
  past date, or a party larger than the table. The client can fix all of these by changing
  the request.
- `404 Not Found` for an unknown table or booking.

### Leaving the existing endpoints alone

The booking app depends on `/api/reservations`, which deletes rows and has no status. Changing
it would break the app, so bookings are a new resource. The new code checks the old
reservations when deciding if a table is free, because both share the same tables.

The one change that reaches the existing endpoints is in `GlobalExceptionHandler`. Unreadable
JSON and wrongly typed path or query values now return the documented `ApiError` body instead
of Spring's default error body. The status code is still 400. The 13 original tests pass
unchanged.

### Keeping history

A booking is never deleted and its details never change. Cancelling sets the status to
`CANCELLED` and appends a `CANCELLED` event. `BookingHistoryRepository` has no update or delete
method, so the log can only grow. To change a booking, the diner cancels and books again, and
both steps show in the history.

### The coming waitlist

`BookingStatus` has a `holdsTable()` method, and the clash check only counts bookings whose
status holds the table. The waitlist can add `WAITLISTED` and `OFFERED` statuses that do not
hold the table, plus matching event types, without changing the check. A table only frees up in
`BookingService.cancel`, so that is where offering it to the next diner in the queue would go.
The create endpoint, the key handling and the history format stay the same.

## Improvement beyond the brief: availability lookup

`GET /api/availability?date=2099-06-01&time=19:30&partySize=4` returns the tables that seat the
party and are free for that two-hour sitting.

Without it, the app has to let a diner pick a table and wait for a 409 to find out it was
taken, then guess again. With it, the app can show only tables that will work, so diners hit
fewer dead ends and the API sees fewer failed attempts. Staff on the phone can also answer
"anything for four at eight?" in one call. The lookup uses the same `Slot.overlaps` rule and
the same capacity check as create, so its answer matches what create will do.

## Tests

52 tests, all passing: the 13 original tests, unchanged, plus 39 new ones.

| Class | What it covers |
| --- | --- |
| `BookingApiTest` (23) | Create (201 + Location), fetch, replay returns 200 and stores nothing new, key reused with another body (422), overlapping slot (409), slot two hours later is fine, slot held by an old-style reservation (409), unknown table (404), party too large, missing and blank key, invalid body with field detail, past date, malformed JSON (all 400), cancel keeps the booking, history order, cancel twice adds no event, cancel frees the slot, unknown booking (404 on each endpoint), non-numeric id (400) |
| `BookingServiceConcurrencyTest` (2) | 20 simultaneous copies of one request make one booking and one event. 20 simultaneous requests with different keys for one slot let exactly one through |
| `AvailabilityApiTest` (5) | Only tables that fit, a booked table is left out, missing parameters, party size 0, bad time format |
| `SlotTest` (4) | The two-hour overlap rule, including the exact two-hour boundary and different dates |
| `OpenApiContractTest` (5) | The live spec lists every status of create, the `ApiError` shape, the key header, the availability parameters, and the existing endpoints |

### What the tests do not cover

- Several app instances or a real database. The lock only works inside one JVM.
- Clashes created through the old `POST /api/reservations`. That endpoint is left as it was,
  so it checks neither bookings nor other reservations. A reservation made through it can
  land on a table that is already booked. Bookings check reservations; the reverse is not
  true until the app moves to `/api/bookings`.
- Key expiry and per-client scoping. Keys are kept forever and shared by all clients. A real
  service would expire them after about a day and scope them to the caller.
- Sittings that run past midnight. A 23:30 booking does not block 00:30 the next day.
- The "no past dates" rule uses the server's time zone and lets a booking for earlier today
  through.
- Authentication. The starter has none and I did not add any.
- Load. Lookups scan the in-memory maps, which is fine for one restaurant but not tested at
  scale.
- I did not measure coverage or run mutation testing (PIT). The only mutation check was
  removing `synchronized` by hand, described above.
