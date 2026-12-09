---
status: accepted
date: 2026-12-10
---

# ADR-0001: Prevent double booking on the server, and show availability live

## Context and Problem Statement

Several renters can look at the same car for the same dates at once.
If the app only checks availability when it loads the fleet, two of them can both pay for the same car.

## Considered Options

* Check availability in the app before booking
* Hold the car for a few minutes when a renter opens the booking screen
* Check and record the booking atomically on the server, and push availability changes to every open fleet screen

## Decision Outcome

Chosen option: "Check and record the booking atomically on the server, and push availability changes to every open fleet screen".

* `InMemoryRentalBackend.book` checks for overlapping days and inserts the booking under one lock. A clash gets `409` with a message naming the car.
* Bookings awaiting a deposit hold the car. A failed deposit or a cancellation frees it.
* The `/availability` WebSocket sends every car's booked days on connect, then each change. The app writes them to Room, so the fleet screen updates live and still works offline.
* Periods are epoch days with an exclusive end, so back-to-back rentals don't clash.

### Consequences

* Good, because the server is the only place that decides, so no client timing can produce a double booking.
* Good, because most renters never reach a clash: the car shows as taken before they tap it.
* Bad, because a renter can still lose a race in the second between seeing a car free and paying. The message makes that clear.
* Neutral, because a real deployment would put the same check in a database transaction or an exclusion constraint instead of an in-process lock.

## Confirmation

`InMemoryRentalBackendTest` covers overlapping and back-to-back periods and freeing a car after a failed deposit.
`ServerTest` checks that a second renter gets `409`, and that another client's live feed sees the car taken.
