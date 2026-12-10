# User-flow, UX and robustness audit: CarRentalApp

Review date: 10 December 2026. Method: [audit-prompt.md](audit-prompt.md). Every finding below points at code or a reproducible path; style preferences are left out.

## Flow map

| Flow | Happy path | Ways it can end badly |
|---|---|---|
| Browse | Pick dates, see which cars are free, live | Offline, car taken while looking |
| Book | Fill in driver, permit (scan or type) and number, pay deposit, approve on phone | Invalid input, scan finds nothing, car taken in the meantime, dropped reply, prompt never answered, prompt declined |
| Status | Deposit settles, booking confirmed | App killed, user leaves the screen, wants to cancel |

## Findings

| ID | Flow | Gap (as the renter experiences it) | Severity | Standard | Fix | Phase | Status |
|---|---|---|---|---|---|---|---|
| CAR-01 | Book | A booking whose deposit is never approved held the car forever, so one abandoned payment took the car off the market | Critical | Reservation holds need a server-enforced expiry, applied lazily on read with a sweeper | Hold window (10 min) applied in availability and every read; 30 s sweeper announces freed cars; late deposits refused | 1 | Fixed |
| CAR-02 | Status | Leaving the status screen lost the booking; its token lived only in navigation state | High | Offline-first: the local database is the source of truth | Bookings saved in Room; My bookings screen | 1 | Fixed |
| CAR-03 | Status | No way to cancel | High | Reversibility of pending actions | Cancel while awaiting the deposit, or when confirmed before the first day; frees the car and updates the live feed | 1 | Fixed |
| CAR-04 | All | Targeted API 35; Google Play requires API 36 for new apps and updates from 31 Aug 2026 | High | Google Play target API policy | compileSdk and targetSdk 36 | 2 | Fixed |
| CAR-05 | All | The database (booking tokens, renter names, permit and phone numbers) was eligible for cloud backup and device transfer | Medium | OWASP MASVS-STORAGE | Database excluded from backup and transfer | 2 | Fixed |
| CAR-06 | Book | Booking errors weren't announced to screen readers | Low | WCAG 2.2 SC 4.1.3 (status messages) | Polite live region on the notice | 2 | Fixed |
| CAR-07 | Browse, Book | The phone and the server each use their own "today"; near midnight in different time zones a valid booking can be refused | Medium | Correctness across time zones | Fix the rental day to the branch's zone (Africa/Kampala) on both sides | 3 | Roadmap |
| CAR-08 | Book | A deposit that lands after expiry is refused, but nothing refunds it | Medium | MoMo reconciliation guidance | Reconciliation by X-Reference-Id and a refund path | 3 | Roadmap |
| CAR-09 | Status | Confirmation doesn't reach a closed app | Medium | Status notifications | FCM push on confirmed, declined and expired | 3 | Roadmap |
| CAR-10 | Book | The permit-number picker is a heuristic tested on sample text only | Low | Measured ML quality | Collect real permit photos (with consent) and measure precision before relying on it | 3 | Roadmap |
| CAR-11 | All | The Room 1→2 migration has no instrumented test (its SQL matches Room's exported schema) | Low | Tested migrations | `MigrationTestHelper` test using the exported schemas | 3 | Roadmap |

## Phase results

**Phase 1.** Hold expiry, cancel, saved bookings and My bookings. Tests: 29 → 35, all passing, including expiry in availability, on read and by sweeper, refusing a late deposit, cancel before and after the start day, and the saved booking list.

**Review hardening.** Code review of this work found more gaps, now fixed with tests (35 → 48):
- A clock stepping back could revive an expired hold after another renter had booked over it; overdue holds are now stored as expired before a new booking is accepted.
- If saving a new booking on the phone failed, the app retried and then dropped a booking the server had accepted; the renter now reaches its status screen either way.
- A late poll reply could move a saved booking back from cancelled to confirmed; saved statuses now only move forward along the booking rules.
- My bookings showed stale statuses until each booking was opened; it now refreshes them when it opens, and keeps the saved ones offline.
- A cancellation refused by the server (its day had reached the start day) showed nothing; it now explains and hides the button. A cancellation whose reply was lost stops showing an error once the server confirms it.
- The status screen showed only a spinner when its first load failed; it now says it is offline.
- A failed status write on the phone no longer hides the server's answer, and one failed request no longer stops My bookings refreshing the rest.
- When a cancel reply is lost, the app asks for the status once before reporting failure, so a confirmed booking that was in fact cancelled shows as cancelled.
- A hold that lapsed between the two checks of one booking request could be booked over without being stored as expired; availability now counts stored statuses only, after storing expiry.
- If the phone can't save a booking, its status screen now says so, and keeps checking and saving it, even after the booking is confirmed, until it is listed in My bookings.

**Phase 2.** API 36, backup exclusions, announced errors. Lint: 0 errors. The unbundled ML Kit library adds no native code; the only native library (Compose graphics path) is 16 KB aligned on every ABI.

## Phase 3 roadmap

CAR-07 to CAR-11 above, plus: Compose UI and screenshot tests, Baseline Profiles, a real deposit integration with refunds, persistent server storage with a database-level exclusion constraint on overlapping bookings, and accounts so bookings follow the renter across devices.

## Sources

- Google Play target API level: [developer.android.com](https://developer.android.com/google/play/requirements/target-sdk), [Play Console Help](https://support.google.com/googleplay/android-developer/answer/11926878)
- 16 KB page sizes: [developer.android.com](https://developer.android.com/guide/practices/page-sizes)
- Android 16 behaviour changes: [developer.android.com](https://developer.android.com/about/versions/16/behavior-changes-16)
- Reservation holds and expiry: [Encore](https://encore.dev/articles/ecommerce-inventory-reservation-backend), [Stripe: limited inventory](https://docs.stripe.com/payments/checkout/managing-limited-inventory)
- MTN MoMo API best practices: [momoapi.mtn.com](https://momoapi.mtn.com/content/html_widgets/j2w89.html)
- OWASP MASVS 2.1.0 and MASWE: [OWASP MAS](https://owasp.org/projects/mobile-application-security), [github.com/OWASP/masvs](https://github.com/OWASP/masvs)
- Compose accessibility: [developer.android.com](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
