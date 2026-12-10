---
status: accepted
date: 2026-12-10
---

# ADR-0006: Booking requests outlive the booking screen

## Context and Problem Statement

The booking request ran in the booking screen's `viewModelScope`.
Pressing Back while it was in flight cleared the ViewModel and cancelled the request.
If the server had already accepted the booking, it held the car and sent a payment prompt, but the phone never saved the booking or its access token.
The renter could approve a payment for a booking that wasn't in My bookings and that they couldn't read or cancel.

## Considered Options

* Block Back while the request is in flight
* Make the repository call `NonCancellable`
* Run the request in an app-wide coroutine scope and let the screen await its result
* Hand the request to WorkManager

## Decision Outcome

Chosen option: "Run the request in an app-wide coroutine scope and let the screen await its result".
`AppContainer.appScope` (a `SupervisorJob` on `Dispatchers.Default`) runs `BookCarUseCase`, retries included. The screen's `viewModelScope` only awaits the result and feeds it to the reducer.
When the screen goes away, the request still finishes, and `RoomBookingRepository.place` saves the booking to My bookings.
Blocking Back traps the renter on a slow network and still loses the booking if the app is swiped away. `NonCancellable` would stop the retries. WorkManager survives process death, but for a request that takes seconds it adds a dependency and a second persistence layer.

### Consequences

* Good, because leaving mid-request can't lose a booking the server accepted.
* Good, because the idempotency key still makes a retry from a reopened screen return the same booking.
* Bad, because a request in flight when the process dies is still lost on the phone. The server's hold then expires unpaid (ADR-0005), unless the renter approves the prompt. Then the booking exists only on the server, and the renter needs the branch's help to find it.

## Confirmation

`BookingViewModelTest` sends a booking, cancels the screen's scope before the reply arrives, and checks that the booking reaches My bookings. The test fails if the request is moved back to `viewModelScope`.
