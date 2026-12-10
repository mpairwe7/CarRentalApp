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
A request that outlives its screen must also keep its idempotency key, or a renter who comes back and pays again starts a second checkout and is told the car is taken, by their own hold. `OpenCheckouts` in `AppContainer` keeps the key for each car and dates until the rental desk answers, so the second attempt returns the first booking.
Once no screen is waiting, nothing holds the booking's access token if the phone can't write it, for example on a full disk. `RoomBookingRepository` keeps such a booking and its token in memory, and saves it the next time My bookings refreshes.
Blocking Back traps the renter on a slow network and still loses the booking if the app is swiped away. `NonCancellable` would stop the retries. WorkManager survives process death, but for a request that takes seconds it adds a dependency and a second persistence layer.

### Consequences

* Good, because leaving mid-request can't lose a booking the server accepted.
* Good, because paying again from a reopened screen returns the same booking, even when the first reply never arrived.
* Bad, because `OpenCheckouts` lives in memory. If the process dies mid-request, only a screen that Android restores still has the key, from its saved state. Otherwise the server's hold expires unpaid (ADR-0005), unless the renter approves the prompt. Then the booking exists only on the server, and the renter needs the branch's help to find it.
* Bad, because the key is tied to the car and dates, while the server also checks the permit and phone. Changing either after a failed attempt is refused once as a reused checkout (CAR-47).

## Confirmation

`BookingViewModelTest` sends a booking, cancels the screen's scope before the reply arrives, and checks that the booking reaches My bookings. The test fails if the request is moved back to `viewModelScope`.
A second test loses every reply to the first attempt, opens the screen again, and checks that paying returns the first booking. It fails when each screen makes its own key.
A third test fills the disk, leaves the screen, frees the disk, and checks that refreshing My bookings saves the booking.
