# Configuration

This page lists every setting, limit and tool version, and the file that holds it.

## Server settings

The server reads these environment variables when it starts. They are read in `server/src/main/kotlin/me/mpairwelauben/rental/server/Application.kt`.

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `8080` | The TCP port. The server listens on every network interface. |
| `HOLD_WINDOW_SECONDS` | `600` | How long an unpaid booking holds its car. After that the booking is `EXPIRED`. |

A value that is not a whole number is ignored, and the default applies.

These values are fixed in the code:

| Value | Setting | Where |
|---|---|---|
| 30 seconds | How often the server announces cars freed by expired holds. Availability already ignores an expired hold before the announcement. | `Application.module` |
| 6 cars | The fleet | `SampleFleet` in `shared/src/commonMain/kotlin/me/mpairwelauben/rental/shared/InMemoryRentalBackend.kt` |

### The simulated deposit

The server stands in for the mobile-money provider. `confirmDepositLater` settles each new booking by the last three digits of the payer's number.

| Payer's number ends in | Outcome | When |
|---|---|---|
| `000` | `DEPOSIT_FAILED` | 5 seconds after the booking |
| `999` | No answer. The booking becomes `EXPIRED`. | When `HOLD_WINDOW_SECONDS` have passed |
| Anything else | `CONFIRMED` | 5 seconds after the booking |

## App settings

| Setting | Default | How to change it | Where |
|---|---|---|---|
| Server address | `http://10.0.2.2:8080`, the computer that runs the emulator | Pass `-PrentalApiUrl=<url>` to Gradle. The value becomes `BuildConfig.API_BASE_URL`. | `app/build.gradle.kts` |
| WebSocket address | The server address with `http` replaced by `ws`, plus `/availability` | Follows the server address | `AppContainer` in `app/src/main/java/me/mpairwelauben/rental/RentalApp.kt` |
| Hosts allowed over plain HTTP | `10.0.2.2` and `localhost` | Edit the file. Every other host needs HTTPS. | `app/src/main/res/xml/network_security_config.xml` |
| Data kept out of backups and device transfers | The whole Room database | Edit the files | `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/backup_rules.xml` |

These timings are fixed in the code:

| Value | Setting | Where |
|---|---|---|
| 3 attempts | How many times one Pay sends the booking before the app says that it couldn't reach the rental desk | `BookCarUseCase` |
| 3 seconds | How often the status screen asks for the booking while the deposit is pending | `StatusViewModel` |
| 1 second, doubling to 30 seconds, less up to 20% | The wait before a retry of the status check and of the WebSocket | `backoffDelayMillis` in `shared/src/commonMain/kotlin/me/mpairwelauben/rental/shared/Backoff.kt` |
| 2 seconds, then 4 seconds, less up to 20% | The wait before the second and the third attempt of a booking | `BookCarUseCase` and `backoffDelayMillis` |

## Business rules

The app and the server share these rules through the `shared` module, so they can't disagree.

| Rule | Value | Where |
|---|---|---|
| Rental length | 1 to 30 days | `RentalPeriod.MAX_DAYS` |
| Earliest pickup | Today | `RentalPeriod.of` |
| Weekly discount | 10% off the rental for 7 days or more | `Pricing.WEEKLY_DISCOUNT_PERCENT` |
| Deposit | Economy UGX 200,000. Van UGX 300,000. Pickup UGX 400,000. SUV UGX 500,000. | `CarCategory` |
| Driver's name | 2 to 60 characters | `RenterName` |
| Permit number | 6 to 12 letters and digits, with at least two digits. Spaces are removed first. | `PermitNumber.parse` |
| Mobile-money networks | MTN MoMo (76, 77, 78) and Airtel Money (70, 74, 75) | `MobileMoneyNumber.parse` |
| What makes two requests the same checkout | The car, the period, the parsed permit number and the parsed payer | `checkoutOf` |
| Allowed status changes | See [Booking statuses](api.md#booking-statuses) | `BookingFlow` |

## App identity and platform levels

| Setting | Value |
|---|---|
| `applicationId` | `me.mpairwelauben.rental` |
| `versionName` and `versionCode` | `1.0` and `1` |
| `minSdk` | 26 (Android 8.0) |
| `targetSdk` and `compileSdk` | 36 (Android 16) |
| Permissions | `android.permission.INTERNET` only |
| Release build | R8 shrinks code and resources. No signing configuration is set. |
| Room schema version | 2, with tables `cars`, `busy_periods` and `my_bookings` |

## Tool versions

`gradle/libs.versions.toml` is the source for library versions. This table lists the versions that decide what you install.

| Tool | Version | Where |
|---|---|---|
| JDK | 17 | `app/build.gradle.kts`, `.github/workflows/ci.yml` |
| Gradle | 8.14.3 | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin | 8.11.1 | `gradle/libs.versions.toml` |
| Kotlin | 2.2.0 | `gradle/libs.versions.toml` |
| Android SDK platform for the build | 36 | `app/build.gradle.kts` |
| Android SDK level for JVM UI tests | 35. Robolectric needs Java 21 for level 36. | `@Config(sdk = [35])` in the tests under `app/src/test/java/me/mpairwelauben/rental/ui` |

## Review and CI settings

| File | What it sets |
|---|---|
| `.github/workflows/ci.yml` | The checks that run on each pull request and on `main` |
| `.coderabbit.yaml` | CodeRabbit reviews pull requests into any base branch |
