# Restart the demo server

Use this runbook when you stop and start the demo server and phones have bookings from before.

The server keeps every booking in memory. A restart loses all of them, and every car is free again.

## Know what the phones still show

A phone saves its bookings and their tokens in its own database.

- **My bookings** still lists each booking, with the last status that the phone saw.
- The server no longer knows those bookings. It answers `404` for each one.
- Opening such a booking shows a spinner and **Offline · checking again shortly**. The screen keeps retrying and never loads.

The app treats the `404` as a network failure. It can't tell a booking that the server forgot from a server that it can't reach. The accessibility and adaptive audit lists this gap as CAR-52.

## Clear a phone

Clear the app's storage. This removes the saved fleet and the saved bookings.

```bash
adb shell pm clear me.mpairwelauben.rental
```

Then open the app again. It downloads the fleet from the server.

## Restart without surprise

1. Tell the people who are testing that their bookings will be gone.
2. Stop the server with Ctrl+C.
3. Start it again.

	```bash
	./gradlew :server:run
	```

4. Check that it is up.

	```bash
	curl http://localhost:8080/health
	```

5. Clear each test phone, as above.

Persistent storage on the server would remove this runbook. It is listed in [Architecture, section 11](../architecture.md#11-risks-and-technical-debt).
