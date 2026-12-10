# Run the app on a phone

Use this runbook to install the debug app on a real phone and point it at the server on your computer.

The default build reaches the server at `10.0.2.2`, which exists only inside an emulator. A phone needs your computer's address on the network.

1. Connect the phone and your computer to the same network.
2. Find your computer's address on that network, for example `192.168.1.20`.
3. Allow plain HTTP to that address. In `app/src/main/res/xml/network_security_config.xml`, add a line beside the two that are there.

	```xml
	<domain includeSubdomains="false">192.168.1.20</domain>
	```

	Don't commit this line. It is your address, not the project's.

4. Start the server.

	```bash
	./gradlew :server:run
	```

5. From the phone's browser, open `http://192.168.1.20:8080/health`. The page shows `ok`. If it doesn't load, your computer's firewall blocks port 8080, or the network keeps devices apart.
6. Turn on USB debugging on the phone and connect it by USB.
7. Install the app with the server's address.

	```bash
	./gradlew :app:installDebug -PrentalApiUrl=http://192.168.1.20:8080
	```

8. Open **Car Rental** on the phone. The fleet screen lists the cars and shows **Live availability**.

If the fleet screen says that it couldn't load the cars, check step 3 first. Android refuses plain HTTP to a host that the file doesn't list, and the app can't tell that refusal from a network failure.

The permit scanner needs Google Play services on the phone.
