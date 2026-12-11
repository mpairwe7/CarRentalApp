# Build a release APK

Use this runbook to build the app as it would ship: shrunk by R8, with no debug code.

1. Run every check first.

	```bash
	python3 scripts/check_docs.py --self-test && python3 scripts/check_docs.py
	./gradlew :shared:jvmTest :server:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
	```

	On macOS, also run `./gradlew :shared:iosSimulatorArm64Test`. Without a Mac, check that the `shared-on-ios` job passed on the commit that you build.

2. Build the release with the address of the server that it will use. The address must be HTTPS. The app allows plain HTTP only to the local demo server.

	```bash
	./gradlew :app:assembleRelease -PrentalApiUrl=https://<your-server>
	```

3. Find the APK at `app/build/outputs/apk/release/app-release-unsigned.apk`.

The APK is not signed, so a phone refuses to install it. The project has no signing configuration and no release key.

Before a first real release, these decisions are needed. None is made yet.

- Who holds the release key, and where. A key in the repository is not an option.
- Which server the release talks to. The demo server keeps bookings in memory and simulates payment.
- The version. `versionCode` is `1` and `versionName` is `1.0` in `app/build.gradle.kts`.

To check that R8 didn't remove something that the app needs, sign the APK with a debug key and run the booking flow on a device. A build that passes every JVM test can still fail after shrinking.
