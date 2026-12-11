# Architecture

This page explains how CarRentalApp is built and where each part lives.
It follows the 12 sections of the [arc42](https://arc42.org/overview) template, version 9.1.3. The diagrams follow the [C4 model](https://c4model.com/) levels.

For the reasons behind each choice, read the [decision records](adr/README.md). For exact endpoints and settings, read the [API reference](reference/api.md) and [Configuration](reference/configuration.md).

## 1. Introduction and goals

A renter picks dates, sees which cars are free, scans a driving permit, and pays the rental and a refundable deposit with mobile money. The renter can then follow, find and cancel the booking.

The app handles money and personal documents, so the quality goals come before features.

| Priority | Quality goal | What it means here |
|---|---|---|
| 1 | Integrity | One car is never booked by two renters for the same day. One checkout never charges twice. |
| 2 | Privacy | Only the renter who made a booking can read its name, permit number and phone number. |
| 3 | Accessibility | Every flow works with a screen reader, at 200% text, and with a keyboard. The target is WCAG 2.2 level AA. |
| 4 | Resilience | A weak network doesn't lose a booking or show a blank fleet. |
| 5 | Adaptability | Every screen works on a phone, an open foldable and a tablet, in both orientations. |

| Who | What they need from the system |
|---|---|
| Renters | A booking that is certain, a payment that is taken once, and screens that they can read and operate |
| Branch staff | A booking reference that a renter can quote |
| Developers | Rules that live in one place, and tests that run without a device |
| Reviewers and auditors | A path from each requirement to its decision, its code and its test. See [Traceability](traceability.md). |

## 2. Constraints

| Constraint | Effect |
|---|---|
| Android 8.0 (API 26) and later. The app targets Android 16 (API 36). | Edge-to-edge layout and predictive back are required behaviour, not options. |
| The build uses JDK 17. | Robolectric runs the UI tests at API 35, because its API 36 runtime needs Java 21. |
| The rules must also run on iOS. | The `shared` module is Kotlin Multiplatform and holds no Android code. CI runs its tests on the JVM and on the iOS simulator. No iOS app exists yet. |
| Payment is mobile money in Uganda shillings. | Money is whole shillings. The renter approves a prompt on the phone, so payment is asynchronous. |
| The server is a demo. | It keeps bookings in memory and simulates the payment provider. See [section 11](#11-risks-and-technical-debt). |
| No device lab. | Screens are checked on the JVM at six device profiles. Checks that need hardware are listed as open. |
| Google Play requires adaptive layouts for large screens from April 2027. | [ADR-0007](adr/ADR-0007-adaptive-layouts-from-content-constraints.md) |

## 3. Context and scope

```mermaid
flowchart LR
    renter([Renter])
    staff([Branch staff])
    subgraph system [CarRentalApp]
        app[Android app]
        server[Rental server]
    end
    play[Google Play services<br/>text recognition model]
    momo[Mobile-money provider<br/>MTN MoMo, Airtel Money]

    renter -->|picks dates, books, pays, cancels| app
    app <-->|HTTP and WebSocket, JSON| server
    app -->|reads a permit photo on the device| play
    server -.->|asks for the deposit.<br/>Simulated inside the server today| momo
    momo -.->|payment prompt| renter
    renter -.->|quotes the booking reference| staff
```

| Neighbour | What crosses the boundary |
|---|---|
| Renter | Dates, a name, a permit number or a permit photo, a mobile-money number |
| Google Play services | The permit photo goes to the on-device recogniser. The photo doesn't leave the phone. |
| Mobile-money provider | Not connected yet. `confirmDepositLater` in the server plays its part. |
| Branch staff | Outside the system. They hear a booking reference from the renter. |

## 4. Solution strategy

| Goal | Approach | Decision |
|---|---|---|
| Integrity | The server checks for overlapping days and records the booking under one lock. Each checkout carries an idempotency key. | [ADR-0001](adr/ADR-0001-prevent-double-booking-on-the-server.md), [ADR-0006](adr/ADR-0006-booking-requests-outlive-the-screen.md) |
| Integrity | An unpaid booking holds its car for a limited time. | [ADR-0005](adr/ADR-0005-deposit-hold-expiry.md) |
| Privacy | Each booking has a private access token. The permit is read on the device. | [ADR-0004](adr/ADR-0004-booking-access-tokens.md), [ADR-0003](adr/ADR-0003-on-device-permit-recognition.md) |
| Accessibility | Semantics are part of each screen, and an automated check runs on every drawn screen. | [ADR-0008](adr/ADR-0008-accessibility-checks-on-the-jvm.md) |
| Resilience | The app saves the fleet and the renter's bookings on the phone. A booking request outlives its screen. | [ADR-0006](adr/ADR-0006-booking-requests-outlive-the-screen.md) |
| Adaptability | Each screen lays itself out from the space that it is given. | [ADR-0007](adr/ADR-0007-adaptive-layouts-from-content-constraints.md) |
| Testable form logic | The booking form is a pure reducer over one state object. | [ADR-0002](adr/ADR-0002-mvi-for-the-booking-form.md) |
| Rules that can't disagree | The app and the server use the same `shared` code for prices, periods and validation. | [Configuration](reference/configuration.md#business-rules) |

## 5. Building block view

### Level 1: the three modules

```mermaid
flowchart TB
    subgraph phone [Android phone]
        app[app<br/>Kotlin, Jetpack Compose]
        db[(Room database<br/>cars, busy_periods, my_bookings)]
        app --> db
    end
    subgraph host [Server host]
        server[server<br/>Ktor on Netty]
    end
    shared[shared<br/>Kotlin Multiplatform library]

    app -->|GET /cars, POST /bookings,<br/>GET and cancel a booking| server
    server -->|/availability WebSocket| app
    app -. compiled in .-> shared
    server -. compiled in .-> shared
```

| Module | Responsibility | Entry point |
|---|---|---|
| `shared` | Rental periods, prices, permit and phone parsing, booking statuses, the HTTP and WebSocket clients, and the rental desk logic | `shared/src/commonMain/kotlin/me/mpairwelauben/rental/shared` |
| `server` | Serves the API. Simulates the deposit. Expires unpaid holds. | `server/src/main/kotlin/me/mpairwelauben/rental/server/Application.kt` |
| `app` | The four screens, the phone's saved data, and the permit scanner | `app/src/main/java/me/mpairwelauben/rental/RentalApp.kt` |

`InMemoryRentalBackend` lives in `shared`, not in `server`. The server wraps it in HTTP. The app's tests use it directly as a fake server, so they exercise the real booking rules.

### Level 2: inside the app

```mermaid
flowchart TB
    subgraph ui [ui]
        fleet[FleetScreen<br/>FleetViewModel]
        book[BookingScreen<br/>BookingViewModel<br/>BookingReducer]
        status[StatusScreen<br/>StatusViewModel]
        mine[MyBookingsScreen<br/>MyBookingsViewModel]
    end
    subgraph domain [domain]
        usecase[BookCarUseCase]
        ports[FleetRepository<br/>BookingRepository<br/>PermitScanner]
    end
    subgraph data [data]
        cached[CachedFleetRepository]
        room[RoomBookingRepository]
        mlkit[MlKitPermitScanner]
        dao[(RentalDatabase)]
    end
    container[AppContainer<br/>appScope, OpenCheckouts]

    fleet --> ports
    book --> usecase --> ports
    book --> ports
    status --> ports
    mine --> ports
    cached -. implements .-> ports
    room -. implements .-> ports
    mlkit -. implements .-> ports
    cached --> dao
    room --> dao
    container --> ui
    container --> data
```

| Part | Responsibility |
|---|---|
| `ui` | One package for each screen. A screen draws state and sends events. It holds no rules. |
| `domain` | The interfaces that the screens depend on, and `BookCarUseCase`, which retries a booking with the same key. |
| `data` | The implementations: Room for saved data, the `shared` clients for the network, ML Kit for the permit. |
| `AppContainer` | Builds each object once and hands it to the screens. The app has no dependency-injection framework. |

Dependencies point inward. `ui` and `data` know `domain`. `domain` knows only `shared`.

## 6. Runtime view

### A booking whose reply is lost

```mermaid
sequenceDiagram
    actor Renter
    participant Screen as BookingViewModel
    participant Scope as AppContainer.appScope
    participant Server
    participant Phone as Room

    Renter->>Screen: taps Pay
    Screen->>Screen: key = keyFor(checkoutOf(car, dates, permit, phone))
    Screen->>Scope: run BookCarUseCase(key, ...)
    Scope->>Server: POST /bookings
    Server-->>Server: book under the lock, hold the car
    Server--xScope: the reply is lost
    Scope->>Server: POST /bookings, same key
    Server-->>Scope: 200, the same booking and its token
    Scope->>Phone: save the booking and its token
    Scope-->>Screen: Booked
    Screen-->>Renter: the status screen opens
```

The request runs in `appScope`, so it finishes when the renter leaves the screen. The key belongs to the checkout, not to the screen, so a renter who comes back and pays again gets the first booking.

### Live availability

```mermaid
sequenceDiagram
    participant A as Renter A's app
    participant Server
    participant B as Renter B's app

    B->>Server: open /availability
    Server-->>B: every car's busy days, with a version
    A->>Server: POST /bookings for the Vitz
    Server-->>A: 201
    Server-->>B: Vitz busy days, higher version
    B->>B: write to Room, the row shows as taken
```

`CachedFleetRepository` keeps the socket open only while the fleet screen is visible. When the socket drops, the app shows the saved fleet and retries with a growing wait.

### A deposit that is never approved

```mermaid
sequenceDiagram
    actor Renter
    participant App as StatusViewModel
    participant Server

    Renter->>App: opens the status screen
    loop every 3 seconds while the deposit is pending
        App->>Server: GET /bookings/{id}
        Server-->>App: AWAITING_DEPOSIT, holdExpiresAt
    end
    Note over Server: holdExpiresAt passes
    App->>Server: GET /bookings/{id}
    Server-->>App: EXPIRED
    App-->>Renter: the car was released and no money was taken
```

The server treats the hold as expired from the moment the deadline passes, in availability checks and in reads. A sweep every 30 seconds only tells open fleet screens about the freed car.

The allowed status changes are in the [API reference](reference/api.md#booking-statuses).

## 7. Deployment view

No production environment exists. The system runs in two places.

```mermaid
flowchart LR
    subgraph dev [A developer's computer]
        gradle[./gradlew :server:run<br/>JVM, port 8080]
        emu[Android emulator]
        emu -->|http://10.0.2.2:8080| gradle
    end
    subgraph ci [GitHub Actions]
        linux[ubuntu job<br/>docs check, tests, lint, debug build]
        mac[macOS job<br/>shared tests on the iOS simulator]
    end
    phone[A phone on the same network] -->|-PrentalApiUrl| gradle
```

| Where | What runs | How |
|---|---|---|
| A developer's computer | The server and an emulator or a phone | [Set up the project](setup.md), [Run the app on a phone](runbooks/run-the-app-on-a-phone.md) |
| GitHub Actions | Every check, on each pull request and on `main` | `.github/workflows/ci.yml` |

The release build is shrunk by R8 and is not signed. See [Build a release APK](runbooks/build-a-release-apk.md).

## 8. Cross-cutting concepts

**Time.** A rental day is a count of days since 1970-01-01, so no time zone can move a booking to another day. The server's clock decides what "today" is. A moment, such as a payment deadline, is in milliseconds, and the app shows it in the phone's own time format.

**Money.** `Ugx` holds whole shillings in a `Long`. The shilling has no smaller unit, so no rounding happens.

**Parse at the edge.** `PermitNumber.parse`, `MobileMoneyNumber.parse` and `RentalPeriod.of` are the only ways to get those values. The form calls them before it sends, and the server calls them again, because the server can't trust a client.

**Idempotency.** `checkoutOf` names a checkout by its car, dates, permit and payer. The app keeps one key for each open checkout in `OpenCheckouts` and in the screen's saved state. The server returns the first booking when a key comes back with the same checkout, and refuses the key with a different checkout.

**Retries.** Each retry waits twice as long as the one before, up to 30 seconds, less a random part of up to 20%, so phones don't retry together. The status check and the WebSocket start at 1 second. A booking starts at 2 seconds and stops after its third attempt. `backoffDelayMillis` is the one place for that rule.

**Personal data.** A booking can be read only with its token. An unknown id and a wrong token get the same `404`. The idempotency key is a credential too. Sent again with the same checkout, it returns the booking and its token, which is how the app recovers a lost reply. The app makes the key with `UUID.randomUUID()` and keeps it only on the phone. The Room database is excluded from cloud backup and from device transfer. The app allows plain HTTP only to the local demo server. The permit photo comes from the system photo picker, which needs no storage permission, and is read on the device.

**Screen state.** The booking form is MVI: one `BookingState`, and a pure `reduce` function. The other screens are MVVM. State that must survive the app being killed is in `SavedStateHandle`.

**Offline.** The fleet and its busy days are saved in Room and shown when the network is down. The renter's bookings and their tokens are saved in `my_bookings`. A booking that couldn't be written, for example on a full disk, is kept in memory and written at the next refresh. While storage still fails, each refresh keeps it and tries again. If the app's process dies first, the phone loses that booking and its token.

**Accessibility.** Each screen declares headings, click labels, error text, autofill types and live regions. `checkAccessibility` runs Google's Accessibility Test Framework on every drawn screen. It can't replace a person using TalkBack on a device.

**Adaptive layout.** A screen reads the space it is given, not the device type. `Modifier.contentWidth()` caps a form at 600dp, and the fleet is a grid that adds columns as the window widens.

**Testing.** Rules are tested in `shared` on the JVM and on iOS. The server is tested through its HTTP routes. ViewModels are tested against `InMemoryRentalBackend`. Screens are tested and drawn on the JVM with Robolectric, at six device profiles.

## 9. Architecture decisions

The [decision records](adr/README.md) hold each decision, the options that lost, and the test that confirms the decision still holds.

## 10. Quality requirements

Each row is a scenario that a test checks. [Traceability](traceability.md) names the test for each one.

| Goal | Scenario | Expected result |
|---|---|---|
| Integrity | Two renters book the same car for overlapping days. | One gets the booking. The other gets `409` and a message that names the car. |
| Integrity | The reply to a booking is lost and the app sends it again. | One booking exists. |
| Integrity | A renter doesn't approve the payment. | The car is free again after the hold window. |
| Privacy | Someone reads a booking with only its id. | `404`, the same as for an unknown id. |
| Accessibility | Any screen is drawn at any of the six profiles. | The Accessibility Test Framework reports no error and no warning. One result is ignored: low contrast for text that the edge of a scrolling list cuts off ([ADR-0008](adr/ADR-0008-accessibility-checks-on-the-jvm.md)). |
| Accessibility | A renter taps Pay with a wrong field. | The error is shown as text, is announced, and focus moves to the first wrong field. |
| Resilience | The renter leaves the booking screen while the request is in flight. | The booking reaches My bookings. |
| Resilience | The app starts with no network. | The saved fleet is shown, or a message says that the cars couldn't load. |
| Adaptability | The window is 1280dp wide. | A form field is at most 600dp wide, and two cars sit side by side. |
| Adaptability | The text is at 200% on a 360dp phone. | Every action can be reached, and no text is cut off. |

## 11. Risks and technical debt

| ID | Risk or debt | Effect | Next step |
|---|---|---|---|
| | The server keeps bookings in memory. | A restart loses every booking and every hold. | Persistent storage with a database constraint on overlapping bookings |
| | The deposit is simulated. | No money moves. Provider errors, callbacks and reconciliation are not exercised. | A real provider integration |
| CAR-36, CAR-08 | A cancelled, paid booking has no refund path. | The renter must ask the branch. | A product decision on refunds |
| CAR-49 | The renter can't get more time to pay. | A renter who needs longer loses the car. The app may not meet WCAG 2.2.1. | Decide [ADR-0011](adr/ADR-0011-more-time-to-pay.md) |
| CAR-38 | No run on real hardware. | TalkBack, a real foldable, split screen and a stylus are unchecked. | Run the Play Tier 3 checks on devices before April 2027 |
| CAR-39 | UI tests run at API 35, and the app targets 36. | A behaviour that changed in Android 16 can pass the tests and fail on a device. | Move the build to JDK 21 |
| CAR-40 | The Compose libraries are from June 2025. | Fixes and accessibility improvements since then are missing. | Upgrade in its own change, behind the accessibility check |
| CAR-51 | The app shows no open-source notices. | Only the icon's licence is packaged. | A notices screen |
| | `main` has no branch protection. | The pull request rule in [ADR-0009](adr/ADR-0009-changes-land-through-reviewed-pull-requests.md) depends on people following it. | Turn on branch protection in the repository settings |
| | No accounts. | A booking is tied to the phone that made it. A lost phone loses access to the booking. | Accounts, so that bookings follow the renter |

The CAR ids point at the [UX audit](quality/ux-audit-2026-12.md) and the [accessibility and adaptive audit](quality/a11y-adaptive-audit-2026-12.md).

## 12. Glossary

| Term | Meaning |
|---|---|
| Rental period | The pickup day and the return day. The return day is not counted, so a car that comes back on the 15th can go out again on the 15th. |
| Busy days | The periods for which a car is held by a booking |
| Deposit | A refundable amount, set by the car's category, paid with the rental |
| Hold | The time during which an unpaid booking keeps its car. 10 minutes by default. |
| Checkout | One attempt to book: one car, one period, one permit and one payer |
| Idempotency key | A string that the app makes once for each checkout, so that the server can recognise a repeat |
| Access token | The secret that the server returns with a new booking. Reading or cancelling the booking needs it. |
| Booking reference | The booking id, shown on the status screen for the renter to quote at the branch |
| Rental desk | The booking rules on the server. In code, `InMemoryRentalBackend`. |
| Mobile money | Payment from a phone account. Here, MTN MoMo and Airtel Money. |
| Device profile | A window size and setting at which every screen is drawn and checked |
