# CarRentalApp

A car rental app for Android. Pick your dates, see which cars are free (live, as other people book), scan your driving permit with on-device text recognition, and pay the rental and deposit with MTN MoMo or Airtel Money.

| Module | What it is |
|---|---|
| `shared` | Kotlin Multiplatform core (JVM and iOS): rental periods, pricing, permit-number parsing, the booking state machine, the API and WebSocket clients, and the rental desk logic |
| `app` | Android app: Jetpack Compose, type-safe Navigation, an MVI booking form, MVVM elsewhere, Room, ML Kit text recognition |
| `server` | Ktor server: fleet and booking endpoints, a live availability WebSocket, and a simulated deposit |

## How it works

```mermaid
flowchart LR
    subgraph app [Android app]
        Fleet[Fleet screen, MVVM] --> FleetRepo[CachedFleetRepository]
        Book[Booking screen, MVI] --> Reducer[BookingReducer, pure]
        Book --> UseCase[BookCarUseCase]
        Book --> Scanner[ML Kit text recognition]
        FleetRepo --> Room[(Room: cars, busy days)]
    end
    FleetRepo -->|GET /cars| Server[Ktor server]
    Server -->|/availability WebSocket| FleetRepo
    UseCase -->|POST /bookings| Server
```

**No double bookings.** The server checks for overlapping days and records the booking under one lock, so two renters racing for the same car can't both win. The loser gets `409` with a clear message.
A one-day rental is `RentalPeriod(day, day + 1)`, so a car returned on the 15th can go out again on the 15th.

**Availability is live.** The fleet screen keeps a WebSocket open while it's visible. The server sends every car's booked days on connect, then each change, and the app writes them to Room. When someone else books the car you're looking at, it shows as taken within a second. Offline, the saved fleet and availability still show.

**The booking form is MVI.** All screen state lives in one immutable `BookingState`. Every event, from the user (typing, tapping Scan, submitting) or from a side effect (scan result, booking result), is a `BookingMsg`. `BookingReducer.reduce(state, msg)` is a pure function, so the whole form logic is tested without Android. The ViewModel only runs side effects and feeds their results back in.

**The permit is read on the device.** Tapping Scan opens the photo picker, which needs no storage permission. ML Kit's Latin text recogniser reads the photo, and `PermitNumber.findIn` picks the number out of the text: it prefers the token after a "No" label, and ignores dates. The model comes from Google Play services, so it isn't bundled in the APK, and recognition works without a network.

**Booking can't charge twice, and only the renter can read it.** Each checkout has one idempotency key. The app keeps it while the checkout is open, and in the screen's saved state, so it survives the renter leaving the screen and the app being killed. Network failures are retried with the same key. Placing a booking returns a private access token, and reading the booking needs it, so a booking id alone never reveals a renter's name, permit or phone.

**The status screen polls.** Waiting a few seconds for a deposit doesn't justify a socket, so it polls every 3 seconds and stops when the deposit settles.

## Where each concept lives

| Concept | Where |
|---|---|
| Jetpack Compose, Material 3 date range picker, filter chips | `app/.../ui/fleet/FleetScreen.kt` |
| MVI | `app/.../ui/book/BookingState.kt` (state, messages, reducer), `BookingViewModel.kt` (side effects) |
| MVVM | `FleetViewModel`, `StatusViewModel` |
| Clean Architecture | `app/.../domain` (interfaces, `BookCarUseCase`), `app/.../data` (Room, ML Kit, network) |
| AI on the device | `MlKitPermitScanner`, `PermitNumber.findIn` |
| Concurrency and race conditions | `InMemoryRentalBackend.book` (check and insert under one lock) |
| REST and WebSockets | `shared/.../RentalApi.kt`, `shared/.../AvailabilityFeed.kt`, `server/.../Application.kt` |
| Offline-first | `CachedFleetRepository` with Room, live updates applied in transactions |
| Mobile money | `MobileMoneyNumber`, deposit flow and failure path |
| Kotlin Multiplatform | `shared` builds for the JVM and iOS; CI runs its tests on both |
| Accessibility (WCAG 2.2 AA) | Headings, live regions, field errors and autofill types in each screen, checked in `ScreenBehaviourTest`. Google's Accessibility Test Framework runs on every drawn screen in `ScreenshotTest`, [ADR-0008](docs/adr/ADR-0008-accessibility-checks-on-the-jvm.md) |
| Adaptive layouts | Adaptive fleet grid, `Modifier.contentWidth()` in `ui/theme/Theme.kt`, [ADR-0007](docs/adr/ADR-0007-adaptive-layouts-from-content-constraints.md) |
| Unit tests | `shared/src/commonTest`, `app/src/test`, `server/src/test` |
| UI tests and screenshots | `app/src/test/.../ui`: Compose tests on the JVM with Robolectric |

## Run it

You need JDK 17 and the Android SDK (API 36). The emulator needs a Google Play system image for ML Kit. For a first run with the expected output at each step, follow [Set up the project and book a car](docs/setup.md).

```bash
./gradlew :server:run
```

```bash
./gradlew :app:installDebug
```

The emulator reaches your computer at `10.0.2.2`, the default. For a phone on the same network, pass `-PrentalApiUrl=http://<your-computer>:8080` and add that address to `network_security_config.xml`.

The demo server confirms deposits after 5 seconds. A number ending in `000` declines, and one ending in `999` never answers, so the hold expires after `HOLD_WINDOW_SECONDS` (600 by default). Both free the car again.
It keeps everything in memory, so restarting it clears bookings.

## Test it

```bash
./gradlew :shared:jvmTest :server:test :app:testDebugUnitTest
```

The app tests include Compose UI tests that run on the JVM with Robolectric. They also render every screen at phone, 200% text, landscape, foldable, tablet and dark settings into `app/build/screenshots/`, and fail if a render has an accessibility problem that Google's Accessibility Test Framework can detect.

`python3 scripts/check_docs.py` checks that the docs point at files and tests that exist.

On macOS, `./gradlew :shared:iosSimulatorArm64Test` runs the shared tests on the iOS simulator.

## Quality audit

The December 2026 audit of user flows, UX and robustness is in [docs/quality/ux-audit-2026-12.md](docs/quality/ux-audit-2026-12.md), and the reusable prompt behind it is [docs/quality/audit-prompt.md](docs/quality/audit-prompt.md). It added deposit-hold expiry, cancelling a booking, a My bookings screen, announced errors, and Android 16 targeting.

The second pass, [docs/quality/a11y-adaptive-audit-2026-12.md](docs/quality/a11y-adaptive-audit-2026-12.md), covers flow gaps, WCAG 2.2 AA and large screens. It added a confirmation before cancelling, kept bookings safe when the renter leaves mid-request, explained form errors, made text readable at 200%, and laid the app out for foldables and tablets ahead of Google Play's April 2027 adaptive requirement.

## Documentation

[docs/README.md](docs/README.md) is the map. The main pages:

- [Set up the project and book a car](docs/setup.md), a tutorial
- [Architecture](docs/architecture.md), in arc42 form with C4 diagrams
- [HTTP and WebSocket API](docs/reference/api.md) and [Configuration](docs/reference/configuration.md)
- [Runbooks](docs/runbooks/README.md), one task each
- [Decision records](docs/adr/README.md), in MADR form
- [Traceability](docs/traceability.md), from each requirement to the test that proves it

## Contributing

Every change lands through a pull request that CI and CodeRabbit check. [CONTRIBUTING.md](CONTRIBUTING.md) has the steps.

## License

[MIT](LICENSE)

The launcher icon uses the "directions_car" glyph from Google's Material Design icons, under the [Apache License 2.0](app/src/main/assets/licenses/material-design-icons-APACHE-2.0.txt). That file is packaged in the app.
