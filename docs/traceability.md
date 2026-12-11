# Traceability

This page links each requirement to the decision behind it, the code that meets it, and the test that proves it.

A test is written as `TestClass::test name`. `scripts/check_docs.py` fails CI when a test named here no longer exists, so a renamed or deleted test can't leave a row without proof.
A row whose last column says "No test" is a known gap, not an oversight.

The goals are the five quality goals in [Architecture, section 1](architecture.md#1-introduction-and-goals).

## Integrity

| ID | Requirement | Decision | Code | Verified by |
|---|---|---|---|---|
| REQ-01 | One car is never booked by two renters for the same day. | ADR-0001 | `InMemoryRentalBackend.book`, `RentalPeriod.overlaps` | `InMemoryRentalBackendTest::aSecondRenterCannotTakeOverlappingDays`<br>`ServerTest::books a car and refuses a second renter for overlapping days with 409`<br>`RentalRulesTest::periodsThatShareADayOverlapButBackToBackOnesDoNot` |
| REQ-02 | Sending a checkout again never books twice. | ADR-0001, ADR-0006 | `BookCarUseCase`, `checkoutOf`, `OpenCheckouts` | `InMemoryRentalBackendTest::retryingWithTheSameKeyReturnsTheSameBooking`<br>`BookCarUseCaseTest::a lost reply is retried with the same key and books once`<br>`BookingViewModelTest::coming back after the reply was lost finds that booking instead of calling the car taken`<br>`BookingViewModelTest::correcting the phone number after a lost reply starts a new checkout` |
| REQ-03 | The server sets the price. A week or more gets 10% off. The deposit follows the car's category. | | `Pricing.quote`, `CarCategory` | `InMemoryRentalBackendTest::bookingPricesTheRentalAndTakesTheCarForThoseDays`<br>`RentalRulesTest::weeklyRentalsGetTenPercentOffAndTheDepositFollowsTheCategory` |
| REQ-04 | An unpaid booking frees its car when the hold window passes. | ADR-0005 | `InMemoryRentalBackend.expireStaleHolds` | `InMemoryRentalBackendTest::anUnpaidHoldStopsBlockingTheCarAfterTheWindow`<br>`InMemoryRentalBackendTest::theSweeperExpiresOnlyOverdueHoldsAndTellsTheFeed`<br>`InMemoryRentalBackendTest::aHoldThatLapsesWhileABookingIsCheckedIsNeverConfirmedTwice`<br>`InMemoryRentalBackendTest::aHoldBookedOverStaysExpiredIfTheClockStepsBack` |
| REQ-05 | A declined deposit frees the car. | ADR-0005 | `InMemoryRentalBackend.advance`, `BookingFlow` | `InMemoryRentalBackendTest::aFailedDepositFreesTheCarAndTellsTheFeed` |
| REQ-06 | A renter can cancel until the rental starts, after a confirmation. Cancelling frees the car. | | `InMemoryRentalBackend.cancel`, `StatusScreen` | `InMemoryRentalBackendTest::bookingsCanBeCancelledUntilTheRentalStarts`<br>`ServerTest::a booking can be cancelled with its token, freeing the car`<br>`ScreenBehaviourTest::cancelling asks first, and Keep booking keeps it`<br>`StatusViewModelTest::a refused cancellation says so and hides the button` |
| REQ-07 | The server refuses details that break a rule, by the same rules that the form uses. | | `PermitNumber.parse`, `MobileMoneyNumber.parse`, `RentalPeriod.of`, `RenterName` | `InMemoryRentalBackendTest::refusesBadPermitsPhonesNamesAndPastDates`<br>`InMemoryRentalBackendTest::driverNameFollowsTheSharedRule`<br>`ServerTest::refuses an invalid permit with 422`<br>`RentalRulesTest::periodMustBeOneToThirtyDaysFromToday`<br>`RentalRulesTest::permitNeedsSixToTwelveLettersAndDigits`<br>`BookingReducerTest::a name longer than the desk accepts is caught before sending` |
| REQ-08 | A form that is being sent can't be sent again. | ADR-0002 | `BookingReducer` | `BookingReducerTest::while submitting the form can't be sent again, and a refusal shows the reason`<br>`BookingReducerTest::a car taken meanwhile can't be paid for again, whatever is edited` |

## Privacy

| ID | Requirement | Decision | Code | Verified by |
|---|---|---|---|---|
| REQ-09 | Only the holder of a booking's access token can read or cancel the booking. The idempotency key that made the booking, sent again with the same checkout, also returns the token, so the key is kept as secret as the token. | ADR-0004, ADR-0006 | `InMemoryRentalBackend.booking`, `bearerToken` in `server/src/main/kotlin/me/mpairwelauben/rental/server/Application.kt` | `InMemoryRentalBackendTest::bookingsAreOnlyReadableWithTheirToken`<br>`ServerTest::a booking can only be read with its access token`<br>`InMemoryRentalBackendTest::retryingWithTheSameKeyReturnsTheSameBooking` |
| REQ-10 | The permit photo is read on the phone, and the number is found in the recognised text. | ADR-0003 | `MlKitPermitScanner`, `PermitNumber.findIn` | `RentalRulesTest::readsThePermitNumberFromRecognisedText`<br>`RentalRulesTest::fallsBackToTheLongestNumberLikeTokenAndIgnoresDates`<br>`BookingReducerTest::a scan fills the permit from the recognised text`<br>`BookingReducerTest::a scan with no number keeps what was typed and says so`<br>No test of the ML Kit call. It needs Google Play services on a device. |
| REQ-11 | Saved bookings and their tokens stay out of cloud backup and device transfer. | | `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/backup_rules.xml` | No test. The two files are the evidence. |
| REQ-12 | The app sends plain HTTP only to the local demo server. | | `app/src/main/res/xml/network_security_config.xml` | No test. The file is the evidence. |

## Accessibility

| ID | Requirement | Decision | Code | Verified by |
|---|---|---|---|---|
| REQ-13 | Every screen, at every device profile, passes the Accessibility Test Framework with no error and no warning. One result is ignored: low contrast for text that the edge of a scrolling list cuts off. | ADR-0008 | `checkAccessibility` in `app/src/test/java/me/mpairwelauben/rental/ui/AccessibilityChecks.kt` | `ScreenshotTest::phone`<br>`ScreenshotTest::phoneLargestFont`<br>`ScreenshotTest::phoneLandscape`<br>`ScreenshotTest::foldableOpen`<br>`ScreenshotTest::tablet`<br>`ScreenshotTest::phoneDark`<br>`AccessibilityGateTest::a small button with no label fails the check`<br>`AccessibilityGateTest::text too faint to read fails the check` |
| REQ-14 | A wrong field is explained in text, is announced, and gets focus. WCAG 3.3.1 and 3.3.3. | ADR-0002 | `BookingScreen`, `BookingReducer` | `ScreenBehaviourTest::tapping Pay with a wrong number says what to fix and moves focus there`<br>`ScreenBehaviourTest::rebuilding the screen after a wrong Pay, as on rotating or unfolding, leaves focus alone`<br>`BookingReducerTest::tapping Pay with a wrong field shows the errors instead of sending` |
| REQ-15 | A screen reader hears what a tap does, which fields are which, and what changed. WCAG 1.3.1, 1.3.5, 4.1.2 and 4.1.3. | | `FleetScreen`, `BookingScreen`, `StatusScreen` | `ScreenBehaviourTest::car rows say what a tap does, and a taken car is disabled`<br>`ScreenBehaviourTest::name and phone declare their autofill types, and sending is spoken`<br>`ScreenBehaviourTest::a permit read from a photo is announced with a request to check it`<br>`ScreenBehaviourTest::the status headline is a heading, and a failed cancel is announced` |
| REQ-16 | The payment deadline is shown, in the phone's own time format. | | `StatusScreen` | `ScreenBehaviourTest::the payment deadline follows the phone's 24-hour clock`<br>`InMemoryRentalBackendTest::bookingTellsTheRenterWhereToCollectAndWhenThePaymentIsDue` |
| REQ-17 | A renter can get more time to pay. WCAG 2.2.1. | ADR-0011, proposed | Not built | Open. CAR-49. |
| REQ-18 | Every flow works with TalkBack on a device. | | | No test. Not yet run on a device. CAR-38. |

## Resilience

| ID | Requirement | Decision | Code | Verified by |
|---|---|---|---|---|
| REQ-19 | A booking that the server accepted reaches My bookings when the renter leaves the screen mid-request. | ADR-0006 | `AppContainer.appScope`, `BookingViewModel` | `BookingViewModelTest::leaving the screen while the booking is sent still saves it to My bookings` |
| REQ-20 | A booking that the phone couldn't save is saved later, and the renter is told meanwhile. | ADR-0006 | `RoomBookingRepository` | `BookingViewModelTest::a booking the phone couldn't save while the renter was away is saved when My bookings next opens`<br>`RoomBookingRepositoryTest::a booking the server accepted is still returned when saving it fails`<br>`RoomBookingRepositoryTest::a booking whose first save failed is saved by the next status check once storage recovers`<br>`StatusViewModelTest::warns while the phone couldn't save the booking, until a status check saves it`<br>`StatusViewModelTest::keeps trying to save a booking that was confirmed while the phone was full` |
| REQ-21 | With no network, the app shows the saved fleet, or says that the cars couldn't load. | | `CachedFleetRepository`, `FleetViewModel` | `ScreenBehaviourTest::a first launch with no network says the cars couldn't load, not that saved ones are shown`<br>`FleetRowsTest::on a first launch the spinner stays until the downloaded cars are on screen` |
| REQ-22 | A renter sees another renter's booking without refreshing. | ADR-0001, ADR-0004 | `AvailabilityFeed`, the `/availability` route | `ServerTest::other renters see the car taken over the live feed`<br>`FleetRowsTest::a car booked on any of the chosen days is marked taken` |
| REQ-23 | The form, the dates and the category survive the app being killed. | | `BookingViewModel`, `FleetViewModel` | `BookingViewModelTest::the form comes back after the app is killed, and the details carry over to the next car`<br>`FleetRowsTest::chosen dates and category come back after the app is killed` |
| REQ-24 | A cancellation whose reply was lost still shows as cancelled, and a late status reply can't undo it. | | `StatusViewModel`, `RoomBookingRepository` | `StatusViewModelTest::a cancellation whose reply was lost shows as cancelled, even once polling has stopped`<br>`StatusViewModelTest::a cancellation that can't reach the server says so and keeps the button`<br>`RoomBookingRepositoryTest::a late poll reply can't undo a cancellation` |
| REQ-25 | My bookings lists each booking with its latest status, and one failed request doesn't block the others. | | `RoomBookingRepository` | `RoomBookingRepositoryTest::a booking stays listed on the phone with its token`<br>`RoomBookingRepositoryTest::refreshing and cancelling update the saved status`<br>`RoomBookingRepositoryTest::opening My bookings catches up on holds that expired meanwhile`<br>`RoomBookingRepositoryTest::one failed request doesn't stop My bookings refreshing the rest` |
| REQ-26 | A booking that can't reach the server stops after three attempts and says so. | | `BookCarUseCase` | `BookCarUseCaseTest::gives up after three failed attempts`<br>`BookCarUseCaseTest::a car taken by someone else is refused with the reason` |

## Adaptability

| ID | Requirement | Decision | Code | Verified by |
|---|---|---|---|---|
| REQ-27 | On a wide window a form keeps a readable width, and cars sit side by side. | ADR-0007 | `Modifier.contentWidth()` in `app/src/main/java/me/mpairwelauben/rental/ui/theme/Theme.kt`, `FleetScreen` | `ScreenBehaviourTest::on a tablet the form keeps a readable width`<br>`ScreenBehaviourTest::on a tablet cars sit side by side` |
| REQ-28 | With large text in landscape, every action can still be reached. WCAG 1.4.4 and 1.4.10. | ADR-0007 | `StatusScreen` | `ScreenBehaviourTest::in landscape with large text every status action can still be reached`<br>`ScreenshotTest::phoneLargestFont`<br>`ScreenshotTest::phoneLandscape` |
| REQ-29 | Every screen works on a real foldable, in split screen and with a stylus. Play adaptive Tier 3. | ADR-0007 | | No test. Not yet run on hardware. CAR-38. |

## Process

| ID | Requirement | Decision | Code | Verified by |
|---|---|---|---|---|
| REQ-30 | Every change reaches `main` through a pull request that CI passed and CodeRabbit reviewed. | ADR-0009 | `.github/workflows/ci.yml` | No test. `main` has no branch protection. See ADR-0009. |
| REQ-31 | A page can't point at a file, a decision record or a test that doesn't exist. | ADR-0010 | `scripts/check_docs.py` | `python3 scripts/check_docs.py --self-test` |
| REQ-32 | The shared rules behave the same on the JVM and on iOS. | | `shared/src/commonMain/kotlin/me/mpairwelauben/rental/shared` | The `shared-on-ios` job in `.github/workflows/ci.yml` runs the `shared` tests on the iOS simulator. |

## Add a row

When a change adds a requirement, add its row in the same pull request. Name the test exactly as it is declared. Then run `python3 scripts/check_docs.py`.
