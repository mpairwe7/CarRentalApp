# Flow, accessibility and adaptive-layout audit: CarRentalApp

Review date: 10 December 2026. Method: [audit-prompt.md](audit-prompt.md), run a second time after the [robustness audit](ux-audit-2026-12.md), with the large-screen and large-text checks added below. IDs continue from that audit.

Every finding points at code, a test or a screenshot. Screenshots come from `ScreenshotTest`, which renders each screen on the JVM at six window sizes and settings.

## What was checked, and against which version

| Area | Standard | Version used |
|---|---|---|
| Accessibility | WCAG 2.2, level AA | W3C Recommendation. WCAG 3.0 is still a Working Draft and doesn't replace 2.2 |
| Large screens | Google Play adaptive app quality guidelines | Tier 3 is required for apps from April 2027 (Google, 18 Nov 2026). Tier 2 was used as the target for layout |
| Android platform | Android 16 (API 36) behaviour changes, Android 17 resizability changes | Edge-to-edge can't be turned off at API 36. From API 37, orientation and resizability limits are ignored on screens 600dp and wider |
| Window sizes | Android window size classes | Compact under 600dp, medium to 840dp, expanded to 1200dp, large to 1600dp |
| Compose | Compose UI 1.8.3, Material3 1.3.2 (BOM 2025.06.01) | Autofill `ContentType`, semantics `heading`, `error`, `liveRegion`, `onClickLabel` |

## Device matrix

| Profile | Window | Why |
|---|---|---|
| Phone | 360 × 740dp | The common low-end Android width |
| Phone, largest text | 360 × 740dp at 200% | WCAG 1.4.4 and Android's largest font setting |
| Phone, landscape | 740 × 360dp | Compact height, WCAG 1.4.10 |
| Foldable, open | 673 × 841dp | Medium width, Play Tier 3 foldable checks |
| Tablet | 1280 × 800dp | Expanded width |
| Phone, dark | 360 × 740dp, night | Dark theme |

## Findings

| ID | Flow | Gap (as the renter experiences it) | Severity | Standard | Fix | Phase | Status |
|---|---|---|---|---|---|---|---|
| CAR-12 | Book | Pressing Back while the booking was being sent cancelled the request. If the server had accepted it, the renter got a payment prompt for a booking missing from My bookings | High | Data integrity; [ADR-0006](../adr/ADR-0006-booking-requests-outlive-the-screen.md) | The request runs in an app-wide scope and saves the booking either way | 1 | Fixed |
| CAR-13 | Status | "Cancel booking" acted on one tap, with no confirmation, beside "Back to cars" | High | WCAG 3.3.4 Error Prevention (Financial); audit prompt, destructive actions | Confirmation dialog; for a paid booking it gives the reference to quote at the branch | 1 | Fixed |
| CAR-14 | Book | Pay stayed greyed out with no reason when a field was wrong, for example a Safaricom number or a 61-character name | High | WCAG 3.3.1 Error Identification, 3.3.3 Error Suggestion | Pay stays enabled. Tapping it shows each field's error, reads it aloud and moves focus to the first wrong field | 1 | Fixed |
| CAR-22 | Browse, My bookings | At 200% text, car rows clipped names, prices and availability ("yota Vitz", "UGX 270,0"). Rows were text buttons, which clip their content | High | WCAG 1.4.4 Resize Text | Rows are clickable list items | 2 | Fixed |
| CAR-24 | Status | The status screen didn't scroll. In landscape or with large text, the cancel error and "Back to cars" were off screen | High | WCAG 1.4.10 Reflow | The screen scrolls | 2 | Fixed |
| CAR-41 | Book | After Back during a slow request, opening the same car again and paying started a second checkout. The renter's own hold made the app say someone else had booked the car, and a booking whose reply was lost couldn't be reached. Found by the independent review of CAR-12 | Medium | Idempotent retries; [ADR-0006](../adr/ADR-0006-booking-requests-outlive-the-screen.md) | The checkout key is kept per car and dates until the desk answers, so paying again returns the first booking. The notice now says the car "was just booked" | 1 | Fixed |
| CAR-48 | Book | If the phone couldn't write the booking (a full disk) after the renter had pressed Back, nothing kept its access token. The booking never reached My bookings, even once space was free. Found by CodeRabbit | Medium | Data integrity; [ADR-0006](../adr/ADR-0006-booking-requests-outlive-the-screen.md) | The repository keeps an unwritten booking and its token, and saves it the next time My bookings opens | 1 | Fixed |
| CAR-49 | Status | The 10-minute payment window can't be turned off, adjusted or extended. A renter who needs longer, for example with a screen reader or a slow network, loses the car and books again. Found by CodeRabbit | Medium | WCAG 2.2.1 Timing Adjustable (Level A) | Not fixed. The deadline is shown, no money is taken when it lapses, and the details stay filled in. See the roadmap | 3 | Open |
| CAR-15 | Book | After "someone just booked this car", Pay stayed enabled and every tap failed again | Medium | No dead ends | The refusal sticks and offers "Choose another car" | 1 | Fixed |
| CAR-17 | Browse | Picking more than 30 days closed the date picker and silently kept the old dates. A same-day return left OK greyed out with no reason | Medium | WCAG 3.3.1 | The picker says why and keeps OK disabled | 1 | Fixed |
| CAR-18 | Browse | A first launch with no network said "No cars match. Try another category." | Medium | Distinct empty and offline states | "Couldn't load the cars. Check your connection" and Try again | 1 | Fixed |
| CAR-19 | Book, Browse | If Android killed the app in the background, which happens on low-memory phones while the photo picker is open, the typed details, dates and category were lost. Picking another car meant typing everything again | Medium | WCAG 3.3.7 Redundant Entry; Play Tier 3 Config_Changes | Form, dates and category in saved state. Driver details carry over to the next car in memory only | 1 | Fixed |
| CAR-20 | Status | No booking reference, pickup branch or payment deadline. "Contact the branch" gave the renter nothing to quote, and the 10-minute approval window was invisible | Medium | Visible system status. Seeing a time limit comes before WCAG 2.2.1, and doesn't meet it (CAR-49) | Bookings carry `branch` and `holdExpiresAt`. The status screen shows the reference, branch and "Approve by 14:32" | 1 | Fixed |
| CAR-23 | Browse, Book | Two-line top bars clipped at large text (the company name, a long car name) | Medium | WCAG 1.4.4 | One-line titles. The connection status moved into the page, and the car name is a heading | 2 | Fixed |
| CAR-25 | Book | Price rows ran together ("Rental, 1 daysUGX") and split numbers across lines ("500,/000") | Medium | WCAG 1.4.4 | The amount moves under its label when space runs out | 2 | Fixed |
| CAR-26 | Book | Name and phone fields didn't declare their purpose, so autofill and assistive tools couldn't fill them | Medium | WCAG 1.3.5 Identify Input Purpose | Autofill `PersonFullName` and `PhoneNumber` | 2 | Fixed |
| CAR-27 | All | Loading, scanning and sending spinners were silent to screen readers | Medium | WCAG 4.1.2 Name, Role, Value | Each spinner says what it waits for | 2 | Fixed |
| CAR-28 | Book, Status | A permit read from a photo, a failed cancel and a refused cancel weren't announced | Medium | WCAG 4.1.3 Status Messages | Live regions. A scanned permit also asks the renter to check it against the permit | 2 | Fixed |
| CAR-32 | All | On tablets, foldables and desktop windows, fields and buttons stretched across the screen and the fleet was one stretched list | Medium | Play adaptive Tier 2: Responsive_adaptive_layouts, UI_Secondary_Elements | A centred 600dp column. The fleet is an adaptive grid | 3 | Fixed |
| CAR-16 | Book | The app accepted names of 61 characters or more; the server then refused with a generic message | Low | One rule, checked on both sides | Shared `RenterName` rule | 1 | Fixed |
| CAR-21 | All | "1 days", "1 seats" | Low | Android plurals | `<plurals>` | 1, 3 | Fixed |
| CAR-29 | Book, Status | No headings to navigate by | Low | WCAG 1.3.1, 2.4.6 | The car name and the status headline are headings | 2 | Fixed |
| CAR-30 | Browse | Rows didn't say whether a tap books the car or opens the date picker | Low | WCAG 4.1.2 | Click labels: "book this car", "choose your dates" | 2 | Fixed |
| CAR-31 | All | Date ranges were read as "right arrow" | Low | Screen-reader legibility | "Sat 12 Dec to Tue 15 Dec" | 1 | Fixed |
| CAR-42 | Book | After one wrong tap on Pay, rotating or unfolding the phone moved focus to a field and opened the keyboard with no tap | Low | WCAG 3.2 Predictable; Play Tier 3 Config_Changes | Focus moves only when Pay is tapped on the screen as shown | 2 | Fixed |
| CAR-43 | Browse | On a first launch with no network, the status line said "showing the saved fleet" above "Couldn't load the cars", and the screen reader announced the wrong one | Low | WCAG 4.1.3 Status Messages | The saved-fleet notice shows only when saved cars are shown. "Couldn't load the cars" is announced | 2 | Fixed |
| CAR-44 | Browse | On a slow phone, "No cars are available" could flash, and be announced, before the downloaded cars appeared | Low | WCAG 4.1.3 | The spinner stays until the list has the cars, or a fresh read finds none | 1 | Fixed |
| CAR-45 | Status | The payment deadline ignored the phone's 12 or 24-hour clock setting | Low | Android date and time formatting | `DateFormat.getTimeFormat` | 1 | Fixed |
| CAR-46 | Book | A name over 60 characters got "Enter the driver's full name", with no mention of the limit | Low | WCAG 3.3.3 Error Suggestion | The message gives the limit | 1 | Fixed |
| CAR-50 | All | The launcher icon uses an Apache 2.0 glyph, and neither the source nor the app carried that licence. Found by CodeRabbit | Low | Apache License 2.0, section 4 | The licence text is packaged in the app's assets and linked from the README | 3 | Fixed |
| CAR-37 | All | Nothing stopped a later change from adding an unlabelled control, a small touch target or faint text. The semantics tests check only what someone thought to assert | Medium | WCAG 1.4.3 Contrast, 2.5.8 Target Size, 4.1.2 Name, Role, Value; [ADR-0008](../adr/ADR-0008-accessibility-checks-on-the-jvm.md) | Google's Accessibility Test Framework runs on all 36 drawings in `ScreenshotTest` and fails the build on an error or a warning | 4 | Fixed |
| CAR-47 | Book | After "Couldn't reach the rental desk", a renter who corrected the permit or the phone and paid again was refused once with "This checkout was already used for a different booking" | Low | Error recovery; [ADR-0006](../adr/ADR-0006-booking-requests-outlive-the-screen.md) | The checkout key follows the car, dates, permit and payer through `checkoutOf`, which the server uses too, so changed details start a new key. The refusal is gone. See the roadmap for what remains | 4 | Reduced |
| CAR-33 | All | In landscape, content could sit under a camera cutout. Material3 1.3's Scaffold insets leave cutouts out, and Android 15 and later draw edge to edge | Low | Android edge-to-edge guidance | Root padding for horizontal cutouts | 3 | Fixed, not checked on a cutout device |
| CAR-34 | Book | With the keyboard open, the form counted the navigation bar twice | Low | Window insets | `consumeWindowInsets` before `imePadding` | 3 | Fixed |
| CAR-35 | All | Dark mode launched on a white window. The app had no launcher icon, so Android showed a generic one, and no themed icon | Low | Android 13 themed icons | Night window theme; adaptive icon with a monochrome layer | 3 | Fixed |

## Evidence

At 200% text, before and after:

<img src="screenshots/phone-font200-fleet-before.png" width="240" alt="Fleet at 200% text before, with car names and prices clipped"> <img src="screenshots/phone-font200-fleet-after.png" width="240" alt="Fleet at 200% text after, with names, prices and availability readable">

On a 1280dp tablet, before and after:

<img src="screenshots/tablet-fleet-before.png" width="480" alt="Tablet before, one stretched list"> <img src="screenshots/tablet-fleet-after.png" width="480" alt="Tablet after, three columns">

In landscape, before and after. Before, "Back to cars" is below the screen and can't be reached. After, the screen scrolls to it:

<img src="screenshots/phone-landscape-status-confirmed-before.png" width="480" alt="Landscape status before, with content cut off"> <img src="screenshots/phone-landscape-status-confirmed-after.png" width="480" alt="Landscape status after, centred and scrollable, with the booking reference">

## Phase results

**Phase 1, flows.** Tests: 48 to 58, all passing. `BookingViewModelTest` checks that a booking sent before Back still reaches My bookings, and it fails when the request is moved back to the screen's scope. It also checks that the form survives the app being killed and carries over to the next car. Reducer tests cover the errors on tapping Pay and the sticky car-taken state. `FleetRowsTest` covers the date-range messages and restoring dates after the app is killed. `ScreenBehaviourTest` checks that cancelling asks first, and that a wrong number moves focus to the phone field.

**Phase 2, accessibility.** Tests: 58 to 62. Compose semantics tests check click labels and disabled rows, the autofill types, the spoken sending state, headings, and live regions for a scanned permit and a failed cancel.

**Phase 3, adaptive.** Tests: 62 to 65. Tests at 1280dp check that a form field is at most 600dp wide and that two cars sit side by side, and a test at 150% text in landscape checks that "Back to cars" can be reached. Lint reports no issues. `ScreenshotTest` adds 36 renders, six screens at six profiles, for people to review. They assert nothing.

**Review round.** An independent reviewer read the three phases and found no blocking bug, and seven smaller gaps. Six are fixed here as CAR-41 to CAR-46, and the seventh was a test that left a coroutine scope open. Tests: 65 to 70. Each new test failed before its fix. They cover paying again after a lost reply, focus staying put when the screen is rebuilt, the first-launch offline message, the first-launch spinner, and the deadline on a 24-hour clock.

**CodeRabbit round.** CodeRabbit reviewed the pull request and raised four points. Three are fixed as CAR-48 and CAR-50 and a screenshot fixture that now carries the pickup branch and payment deadline, so the six profiles render those lines. The fourth is right that showing a deadline doesn't meet WCAG 2.2.1, so CAR-20 no longer claims it and CAR-49 records the open gap. Tests: 70 to 71. The new test failed before its fix.

**Phase 4, an automated check and living documentation.** Tests: 71 to 74, and the 36 drawings now assert. `ScreenshotTest` runs Google's Accessibility Test Framework on each drawing and fails on an error or a warning. The first run reported two results, both for text in a list row that the bottom of the screen cut to a strip 8 pixels tall. The framework marks such results as measured against a scroll edge, and the check ignores that mark and nothing else. `AccessibilityGateTest` proves that the check fails for an unlabelled small button and for faint text. `BookingViewModelTest` covers CAR-47, and the new test failed before the fix. The documentation gained an architecture page, a setup tutorial, reference pages, runbooks, a traceability table and four decision records. `scripts/check_docs.py` checks their links and test names in CI. See [docs/README.md](../README.md).

## Play adaptive Tier 3, required from April 2027

| Requirement | Status |
|---|---|
| Config_Changes, fills the display and isn't letterboxed | No orientation lock or aspect-ratio limit; resizable by default |
| Config_Changes, keeps state | ViewModels keep it across rotation and folding. Saved state now keeps the form, dates and category if the app is killed |
| Config_Combinations, Multi-Window_Functionality, Multi-Resume | Nothing in the code blocks them. Not yet run on a foldable or in split screen |
| Camera_Preview, Media_Projection | Not applicable. The permit is picked with the photo picker, with no camera preview |
| Keyboard_Input, Mouse_Trackpad_Basic | Text fields, keyboard Next and Done, clickable rows with hover and focus from Compose |
| Stylus_Text_Input | Compose text fields accept handwriting on Android 14 and later. Not yet tried with a stylus |

## Roadmap

- **CAR-36. A refund path for a cancelled paid booking.** Product decision needed, together with CAR-08. Until then the cancel dialog tells the renter to ask the branch and gives the booking reference.
- **CAR-38. Tier 3 on real hardware before April 2027.** Run T-Config_Orientation on the 1:1 and 4:3 foldable emulators, split screen, and a stylus. Also use each flow with TalkBack on a device, because the automated check in CAR-37 runs on the JVM and can't judge reading order or wording. For Tier 2, consider a list-detail layout (fleet beside the booking form) and keyboard shortcuts.
- **CAR-39. Robolectric runs SDK 35.** Its SDK 36 runtime needs Java 21, and the build uses 17. Move the build to JDK 21.
- **CAR-40. Compose BOM 2025.06.01 is 18 months old.** 2026.12.00 is current. Upgrade in its own change, then drop the cutout padding if Material3's insets cover it.
- **CAR-47. Changing the permit or phone after "Couldn't reach the rental desk".** The reused-checkout refusal is fixed. One case remains. If the first attempt did reach the server, it holds the car, and the corrected attempt is told that the car is taken. The first booking keeps the car until its payment is declined or its hold lapses, after 10 minutes by default. If its payment is approved first, it keeps the car for good. That payment prompt went to the first phone number. If only the permit changed, it reached the renter, and approving it confirms the booking with the old permit number. A full fix needs the server to let the phone find or cancel the booking that the lost reply made.
- **CAR-49. Let the renter ask for more time to pay.** WCAG 2.2.1 wants a time limit that can be turned off, adjusted or extended, unless the limit is essential. Extending a hold also keeps the car from other renters, so how often and how long is a product decision. It needs a server endpoint that moves `holdExpiresAt`, and a warning before the hold lapses.
- **CAR-52. A booking that the server no longer knows looks like a network failure.** The server answers `404`, and the status screen shows a spinner and "Offline · checking again shortly" for as long as it is open. My bookings keeps the last status that it saw. Today only a restart of the in-memory demo server causes this. Decide what the renter should see and whether the booking leaves My bookings. Found while writing the [restart runbook](../runbooks/restart-the-demo-server.md).
- **CAR-53. A fleet refresh and a live message can land in the wrong order.** The app applies `GET /cars` and each WebSocket message as they arrive, and ignores their `version`. If a refresh answer arrives after a newer message for a car, or a queued message arrives after a newer refresh, that car shows older busy days until its next change. The booking itself is safe, because the server checks availability again. The fix is to keep the last applied version for each car, as the [API reference](../reference/api.md#combine-get-cars-with-the-websocket) describes. Found by CodeRabbit.
- **CAR-51. An open-source notices screen.** The app ships Apache-licensed libraries (AndroidX, Compose, Ktor, kotlinx). Only the icon's licence is packaged so far. A notices screen would show every licence to the person holding the phone.
- **Localisation.** Every string is in resources, with plurals. Only English exists, and server refusal messages other than "car taken" are still the server's English text.

## Sources

- WCAG 2.2: [w3.org/TR/WCAG22](https://www.w3.org/TR/WCAG22/). WCAG 3 status: [w3.org/WAI/WCAG3](https://www.w3.org/WAI/WCAG3)
- Adaptive app quality: [overview](https://developer.android.com/docs/quality-guidelines/adaptive-app-quality), [Tier 3](https://developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-3), [Tier 2](https://developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-2), [Play requirement from April 2027](https://developer.android.com/blog/posts/google-play-adaptive-quality-standards)
- Android 17 resizability: [developer.android.com](https://developer.android.com/about/versions/17/changes/ff-restrictions-ignored)
- Android 16 behaviour changes (edge-to-edge, predictive back): [developer.android.com](https://developer.android.com/about/versions/16/behavior-changes-16)
- Window size classes: [developer.android.com](https://developer.android.com/develop/ui/compose/layouts/adaptive/use-window-size-classes)
- Compose accessibility: [semantics](https://developer.android.com/develop/ui/compose/accessibility/semantics), [testing](https://developer.android.com/develop/ui/compose/accessibility/testing), [API defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults)
- Compose autofill: [developer.android.com](https://developer.android.com/develop/ui/compose/text/autofill)
- Touch target size: [Android Accessibility Help](https://support.google.com/accessibility/android/answer/7101858)
