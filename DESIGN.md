# Design note: reserve a table safely

Written before any code was changed. The baseline `mvn test` run (13 tests, all passing)
is saved in `docs/baseline-test-run.txt`.

## How an existing request flows today

`POST /api/reservations` goes through these layers:

1. `ReservationController.create` binds the JSON body to `ReservationRequest` and `@Valid`
   runs Bean Validation. A failure throws `MethodArgumentNotValidException`, which
   `GlobalExceptionHandler.invalid` turns into a 400 with a `fields` map.
2. `ReservationService.create` checks that the table exists (`NotFoundException` becomes a 404),
   builds a `Reservation` and saves it.
3. `ReservationRepository.save` gives it the next id from an `AtomicLong` and puts it in a
   `ConcurrentHashMap`.
4. Back in the controller, the entity is mapped to `ReservationResponse` and returned as 201
   with a `Location` header.

Nothing on this path stops two reservations for the same table and time, and a retried
request creates a second row. I leave this endpoint exactly as it is, because the booking app
depends on it.

## Resource model

A new resource, `booking`, sits next to the existing `reservation`. A booking has an id, a
table, a date, a start time, a party size, the guest's name and phone, and a status
(`CONFIRMED` or `CANCELLED`). A booking is never deleted and its details never change.
Cancelling changes the status. Every change also adds an event (`CREATED`, `CANCELLED`) with a
timestamp to an append-only history, so a disputed booking can be reconstructed.

I chose a new resource over changing `/api/reservations` because the old contract deletes rows
and has no status, and changing that would break the app.

A table is held for a two-hour sitting. Two bookings on the same table clash when they are on
the same date and start less than two hours apart. The check covers confirmed bookings and
reservations made through the old endpoint, since both use the same tables.

## Endpoints

| Verb | URI | Success | Errors |
| --- | --- | --- | --- |
| POST | `/api/bookings` (header `Idempotency-Key`) | 201 + `Location` (new), 200 (replay) | 400, 404, 409, 422 |
| GET | `/api/bookings/{id}` | 200 | 404 |
| POST | `/api/bookings/{id}/cancellation` | 200 | 404 |
| GET | `/api/bookings/{id}/history` | 200 | 404 |
| GET | `/api/availability?date=&time=&partySize=` | 200 | 400 |

Status codes for `POST /api/bookings`:

- 201 Created: a new booking was stored. `Location` points at `/api/bookings/{id}`.
- 200 OK: the same key and the same body were seen before. Nothing new is stored; the original
  booking comes back with header `Idempotent-Replayed: true`. I use 200 and not 201 because
  201 means this request created something, and it did not.
- 400 Bad Request: invalid body (field-level detail in `fields`), a missing or blank
  `Idempotency-Key`, a date in the past, or a party larger than the table seats.
- 404 Not Found: the table does not exist.
- 409 Conflict: the table is already held for an overlapping time. The body does not reveal
  who holds it.
- 422 Unprocessable Content: the key was already used with a different body. This follows the
  IETF Idempotency-Key draft and keeps "you reused a key by mistake" apart from "the table is
  taken".

Errors use the existing `ApiError` shape: `timestamp`, `status`, `error`, `message`, `fields`.
To keep that true for every 400, the global handler will also catch unreadable JSON, missing
headers or query parameters, and values of the wrong type. Existing endpoints see one change
from this: those errors now return the `ApiError` body instead of Spring's default body. Their
status codes stay the same.

## What happens when the same request arrives twice

The client generates a key (a UUID) once per booking attempt and sends it on every retry of
that attempt. The service stores the key on the booking.

1. First request, key `K`: no booking has `K`. The service checks the table, the party size and
   the slot, saves booking 1 with key `K`, writes a `CREATED` event and returns 201.
2. Retry, key `K`, same body: booking 1 already has `K` and its details match. Nothing is
   saved and no event is written. The response is 200 with booking 1.
3. Key `K` with a different body: 422, nothing is saved.

State after a retry: one booking, one `CREATED` event, and the next booking will get id 2.

If both copies arrive at the same moment (the first is still running when the app times out
and retries), `BookingService.create` is `synchronized`, so the "look up key, check slot, save"
steps run for one request at a time. The second copy then finds the key and replays. This
works because the app runs as one instance with an in-memory store. With a database I would
put a unique constraint on the key and on table plus slot, and let the database reject the
second insert.

Why a key and not "same table, same time, same phone means a duplicate": the server cannot
tell a retry from a guest who really wants to book again, and a key makes the client's intent
explicit. The slot check still runs, so even two different keys cannot double-book a table.

Cancelling is idempotent too: cancelling a cancelled booking returns 200 with the booking and
adds no event.

## The waitlist that is coming

The status lives in an enum with a `holdsTable()` method, and the clash check only counts
bookings that hold the table. A waitlist adds statuses such as `WAITLISTED` and `OFFERED` that
do not hold it, and new event types. Cancellation is the one place a table frees up, so that
is where offering it to the next person in the queue goes. The create endpoint, the
idempotency handling and the history stay as they are.
