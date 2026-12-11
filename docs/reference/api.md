# HTTP and WebSocket API

The server in `server/src/main/kotlin/me/mpairwelauben/rental/server/Application.kt` serves this API. The types are in `shared/src/commonMain/kotlin/me/mpairwelauben/rental/shared/Booking.kt` and `shared/src/commonMain/kotlin/me/mpairwelauben/rental/shared/Cars.kt`.

Bodies are JSON. A request with a body needs `Content-Type: application/json`. The server and the app both ignore fields that they don't know.

## Conventions

| Thing | Form |
|---|---|
| A day | Days since 1970-01-01, as an integer. 2026-12-10 is `20797`. |
| A rental period | `{"startDay": 20799, "endDay": 20801}`. The car goes out on `startDay` and comes back on `endDay`. A one-day rental ends the day after it starts. |
| Money | Whole Uganda shillings, as an integer. |
| A moment | Milliseconds since 1970-01-01T00:00:00Z. |
| A phone number in a response | `+256` followed by nine digits. |
| A field at its default | Left out of the response. `version` is absent while it is `0`. `branch` is absent while it is empty. `holdExpiresAt` is absent while it is null. |

## Endpoints

| Method and path | Purpose | Needs the booking's token |
|---|---|---|
| `GET /health` | Liveness | No |
| `GET /cars` | The fleet, and the periods each car is taken | No |
| `POST /bookings` | Book a car and start the deposit | No |
| `GET /bookings/{id}` | Read one booking | Yes |
| `POST /bookings/{id}/cancel` | Cancel one booking | Yes |
| `GET /availability` (WebSocket) | Live changes to the periods each car is taken | No |

### GET /health

Returns `200` with the text `ok`.

### GET /cars

Returns `200` with a `FleetResponse`.

```json
{
  "cars": [
    {"id": "vitz", "name": "Toyota Vitz", "year": 2016, "category": "ECONOMY", "seats": 5,
     "transmission": "AUTOMATIC", "dailyRate": 90000, "branch": "Kampala Road"}
  ],
  "busy": {"vitz": [{"startDay": 20799, "endDay": 20801}]},
  "version": 1
}
```

| Field | Meaning |
|---|---|
| `cars[].category` | `ECONOMY`, `SUV`, `VAN` or `PICKUP`. The category sets the deposit. |
| `cars[].transmission` | `AUTOMATIC` or `MANUAL`. |
| `busy` | For each car id, the periods held by a booking that is `AWAITING_DEPOSIT` or `CONFIRMED`. A deposit hold that passed its deadline is not listed. |
| `version` | The count of availability changes since the server started. It starts again from 0 when the server restarts. |

### POST /bookings

Request body, a `BookRequest`:

```json
{
  "idempotencyKey": "demo-key-1",
  "carId": "vitz",
  "period": {"startDay": 20799, "endDay": 20801},
  "renterName": "Sarah Nakato",
  "permitNumber": "UG48217735",
  "payerPhone": "0772123456"
}
```

| Field | Rule |
|---|---|
| `idempotencyKey` | A random string that the client makes once for each checkout, as hard to guess as a version 4 UUID. A checkout is one car, one period, one permit number and one payer. The key is a secret. See [The idempotency key is a credential](#the-idempotency-key-is-a-credential). |
| `carId` | An `id` from `GET /cars`. |
| `period` | 1 to 30 days long. `startDay` is today or later, by the server's clock. |
| `renterName` | 2 to 60 characters after the spaces at each end are removed. |
| `permitNumber` | 6 to 12 letters and digits, with at least two digits. The server removes spaces and makes letters capital before it checks. |
| `payerPhone` | An MTN (76, 77, 78) or Airtel (70, 74, 75) Uganda mobile number. |

The server prices the booking. A client can't send a price.

Responses:

| Status | When | Body |
|---|---|---|
| `201 Created` | The booking was made. | `PlacedBooking` |
| `200 OK` | The key was already used for the same checkout. No new booking is made. | A `PlacedBooking` with the same booking as it now stands, for example `CONFIRMED`, and the same `accessToken` |
| `409 Conflict` | The car is taken for some of those days. | `BookingProblem` with `reason` `CAR_UNAVAILABLE` |
| `409 Conflict` | The key was already used for a different checkout. | `BookingProblem` with `reason` `KEY_REUSED` |
| `422 Unprocessable Entity` | A field breaks a rule, or the car doesn't exist. | `BookingProblem` with `reason` `INVALID_BOOKING` |
| `400 Bad Request` | The body is not a `BookRequest`. | None |
| `415 Unsupported Media Type` | The `Content-Type` is not JSON. | None |

A `PlacedBooking`:

```json
{
  "booking": {
    "id": "0b22c317-2f04-458f-a809-924c7e50c35d",
    "carId": "vitz",
    "carName": "Toyota Vitz",
    "period": {"startDay": 20799, "endDay": 20801},
    "renterName": "Sarah Nakato",
    "permitNumber": "UG48217735",
    "payer": "+256772123456",
    "rental": 180000,
    "deposit": 200000,
    "status": "AWAITING_DEPOSIT",
    "createdAt": 1796912657049,
    "branch": "Kampala Road",
    "holdExpiresAt": 1796913257049
  },
  "accessToken": "f5c6bc09-54df-424b-ac02-e93690740481"
}
```

`accessToken` is returned only in an answer to `POST /bookings`. Keep it. Every later request about this booking needs it.

#### The idempotency key is a credential

A request with the same key and the same checkout gets the booking and its `accessToken` again. The request doesn't carry the token. That is how a client recovers a booking whose reply was lost. Anyone who holds the key and knows the checkout details can do the same. Make the key with a secure random generator, keep it on the device, and don't log it or send it anywhere else.

A `BookingProblem`:

```json
{"reason": "CAR_UNAVAILABLE", "message": "Toyota Vitz was just booked for some of those days. Pick other dates or another car."}
```

`message` is written for the renter. Branch on `reason`, not on `message`.

### GET /bookings/{id}

Send the token as `Authorization: Bearer <accessToken>`.

| Status | When | Body |
|---|---|---|
| `200 OK` | The id and the token match. | `Booking` |
| `404 Not Found` | The id is unknown, the token is wrong, or the token is missing. The three cases look the same. | None |

### POST /bookings/{id}/cancel

Send the token as `Authorization: Bearer <accessToken>`. The request has no body.

| Status | When | Body |
|---|---|---|
| `200 OK` | The booking is now `CANCELLED` and the car is free. | `Booking` |
| `409 Conflict` | The booking can't be cancelled. It already ended, or it is `CONFIRMED` and its `startDay` is today or earlier. | The `Booking` as it now stands. A hold that passed its deadline is returned as `EXPIRED`. |
| `404 Not Found` | The id is unknown, the token is wrong, or the token is missing. | None |

### WebSocket /availability

Each message is a text frame that holds one `AvailabilityChanged`.

```json
{"carId": "vitz", "busy": [{"startDay": 20799, "endDay": 20801}], "version": 1}
```

- On connect, the server sends one message for each car, with the car's current `busy` list.
- After that, the server sends one message each time a car's `busy` list changes.
- `busy` is the whole list for that car, not a difference. Replace what you hold.
- On one connection, the messages for a car arrive in order. Apply each one as it comes.
- Don't compare `version` across connections. It starts again from 0 when the server restarts, so a value kept from an earlier connection can hide every new message.
- A connection that reads slowly can miss messages. The server holds up to 64 changes that a connection hasn't been sent, and drops the oldest when there are more. The socket stays open. A car whose last change was dropped stays out of date until its next change. To catch up, reconnect or call `GET /cars`.
- The server ignores frames from the client.

#### Combine GET /cars with the WebSocket

While the server runs, `GET /cars` and the WebSocket count with the same `version`. A client that uses both can get them in either order, so an older answer can arrive after a newer one. To combine them:

1. Keep the last `version` that you applied for each car.
2. When a `GET /cars` answer arrives, apply a car's `busy` list only if the answer's `version` is higher than the one kept for that car. Then keep the answer's `version` for that car.
3. When a WebSocket message arrives, apply it only if its `version` is higher than the one kept for its car. Then keep its `version`.
4. Each time the socket connects, forget the kept versions. The server may have restarted, and its count started again from 0.

## Booking statuses

```mermaid
stateDiagram-v2
    [*] --> AWAITING_DEPOSIT: POST /bookings
    AWAITING_DEPOSIT --> CONFIRMED: the deposit is approved
    AWAITING_DEPOSIT --> DEPOSIT_FAILED: the deposit is declined
    AWAITING_DEPOSIT --> EXPIRED: holdExpiresAt passes
    AWAITING_DEPOSIT --> CANCELLED: cancel
    CONFIRMED --> CANCELLED: cancel before startDay
    DEPOSIT_FAILED --> [*]
    EXPIRED --> [*]
    CANCELLED --> [*]
```

| Status | Holds the car | Can be cancelled |
|---|---|---|
| `AWAITING_DEPOSIT` | Yes, until `holdExpiresAt` | Yes |
| `CONFIRMED` | Yes | Until the day before `startDay` |
| `DEPOSIT_FAILED` | No | No |
| `EXPIRED` | No | No |
| `CANCELLED` | No | No |

`BookingFlow.canMove` holds these rules. No other move is possible.

## What the demo server does not do

- It doesn't keep data across a restart. Bookings live in memory.
- It doesn't call a mobile-money provider. It settles each deposit itself. See [Configuration](configuration.md#the-simulated-deposit).
- It doesn't refund a cancelled, paid booking.
- It has no accounts. The access token of a booking is the only credential.
