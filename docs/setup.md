# Set up the project and book a car

In this tutorial we start the rental server, book a car from the command line, watch the deposit clear, and then make the same booking from the Android app.
At the end you have a working checkout on your computer and you know that the tests pass.

## Before you start

Install these tools:

- Git
- JDK 17
- Python 3
- Android Studio, with the Android SDK platform for API 36
- `curl`

The first part needs Git, the JDK and `curl`. The Android tools are for the app. Python runs the docs check at the end.

## Get the code and run the fastest tests

First, clone the repository and go into it.

```bash
git clone https://github.com/mpairwe7/CarRentalApp.git
cd CarRentalApp
```

Now run the tests of the shared rental rules.

```bash
./gradlew :shared:jvmTest
```

The first run downloads Gradle and the libraries. The output ends with this line:

```
BUILD SUCCESSFUL
```

## Start the server

Start the server and leave it running.

```bash
./gradlew :server:run
```

Gradle stays at `:server:run` while the server is up. That is the running state, not a stall.

Open a second terminal for the rest of this part. Ask the server whether it is up.

```bash
curl http://localhost:8080/health
```

The server answers:

```
ok
```

## Look at the fleet

Ask for the cars.

```bash
curl http://localhost:8080/cars
```

The answer lists six cars. It starts like this:

```
{"cars":[{"id":"vitz","name":"Toyota Vitz","year":2016,"category":"ECONOMY","seats":5,"transmission":"AUTOMATIC","dailyRate":90000,"branch":"Kampala Road"},
```

It ends with a `busy` list for each car. Every list is empty, because nobody has booked yet.

## Book a car

The API counts days from 1 January 1970. We work out a pickup day two days from now and a return day two days after that.

```bash
START=$(( $(date +%s) / 86400 + 2 ))
END=$(( START + 2 ))
```

Now book the Toyota Vitz for those two days.

```bash
curl -X POST http://localhost:8080/bookings \
  -H 'Content-Type: application/json' \
  -d "{\"idempotencyKey\":\"tutorial-1\",\"carId\":\"vitz\",\"period\":{\"startDay\":$START,\"endDay\":$END},\"renterName\":\"Sarah Nakato\",\"permitNumber\":\"UG48217735\",\"payerPhone\":\"0772123456\"}"
```

The server answers with the booking and a private token. Your ids and times differ.

```
{"booking":{"id":"0b22c317-2f04-458f-a809-924c7e50c35d","carId":"vitz","carName":"Toyota Vitz", ... "rental":180000,"deposit":200000,"status":"AWAITING_DEPOSIT", ... },"accessToken":"f5c6bc09-54df-424b-ac02-e93690740481"}
```

Notice three things:

- `rental` is 180000. That is two days at UGX 90,000. The server set the price, not us.
- `status` is `AWAITING_DEPOSIT`. The car is held for us while the payment is pending.
- `accessToken` appears only in this answer. We need it to read the booking.

Copy the `id` and the `accessToken` from your answer into two variables.

```bash
ID=<the id from your answer>
TOKEN=<the accessToken from your answer>
```

## Watch the deposit clear

The demo server approves a deposit after five seconds. Read the booking.

```bash
curl http://localhost:8080/bookings/$ID -H "Authorization: Bearer $TOKEN"
```

The answer now holds this field:

```
"status":"CONFIRMED"
```

Now read the booking without the token.

```bash
curl -i http://localhost:8080/bookings/$ID
```

The first line of the answer is:

```
HTTP/1.1 404 Not Found
```

A booking id alone shows nothing. [ADR-0004](adr/ADR-0004-booking-access-tokens.md) explains why.

## See that nobody else can take the car

Send the same request again, with the same key.

```bash
curl -i -X POST http://localhost:8080/bookings \
  -H 'Content-Type: application/json' \
  -d "{\"idempotencyKey\":\"tutorial-1\",\"carId\":\"vitz\",\"period\":{\"startDay\":$START,\"endDay\":$END},\"renterName\":\"Sarah Nakato\",\"permitNumber\":\"UG48217735\",\"payerPhone\":\"0772123456\"}"
```

The first line is `HTTP/1.1 200 OK`, and the body is the same booking. A retry doesn't book twice.

Now act as a second renter. Change the key to `tutorial-2` and send the request again.

```bash
curl -i -X POST http://localhost:8080/bookings \
  -H 'Content-Type: application/json' \
  -d "{\"idempotencyKey\":\"tutorial-2\",\"carId\":\"vitz\",\"period\":{\"startDay\":$START,\"endDay\":$END},\"renterName\":\"Sarah Nakato\",\"permitNumber\":\"UG48217735\",\"payerPhone\":\"0772123456\"}"
```

The first line is `HTTP/1.1 409 Conflict`, and the body says why:

```
{"reason":"CAR_UNAVAILABLE","message":"Toyota Vitz was just booked for some of those days. Pick other dates or another car."}
```

## Cancel the booking

Give the car back.

```bash
curl -X POST http://localhost:8080/bookings/$ID/cancel -H "Authorization: Bearer $TOKEN"
```

The answer holds `"status":"CANCELLED"`. Ask for the cars again, and the `busy` list for `vitz` is empty.

We now have a full checkout working from the command line.

## Book the same car from the app

Leave the server running.

1. In Android Studio, open **Device Manager** and create a virtual device. Choose a system image for API 36 that has **Google Play**. The permit scanner needs Google Play services.
2. Start the virtual device.
3. Install the app.

	```bash
	./gradlew :app:installDebug
	```

	The output ends with `BUILD SUCCESSFUL`.

4. On the virtual device, open **Car Rental**. The fleet screen lists the six cars and shows **Live availability**.
5. Tap **Choose your dates** and pick a pickup day and a return day. Each car now shows **Available for your dates** and a price.
6. Tap the Toyota Vitz. The **Book a car** screen opens.
7. Type a name, the permit number `UG48217735`, and the phone number `0772 123456`.
8. Tap the button that starts with **Pay**. The next screen reads **Approve the payment on your phone**. After five seconds it reads **Booked. See you at pickup**.
9. Tap **Back to cars**. The Toyota Vitz now shows **Already booked for some of these days**.

The app reached the server at `10.0.2.2`, which is how an emulator sees the computer that runs it.

## Run every check

Stop the server with Ctrl+C. Then run what CI runs.

```bash
python3 scripts/check_docs.py --self-test && python3 scripts/check_docs.py
./gradlew :shared:jvmTest :server:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Both commands succeed. The Gradle command takes several minutes, because it draws every screen at six device profiles and checks each drawing for accessibility problems.

CI also runs the `shared` tests on the iOS simulator. On macOS, run them with `./gradlew :shared:iosSimulatorArm64Test`. Without a Mac, CI runs them on each pull request.

## Where to go next

- To try a declined payment or an expired hold, see [Try each payment outcome](runbooks/try-each-payment-outcome.md).
- To run the app on a real phone, see [Run the app on a phone](runbooks/run-the-app-on-a-phone.md).
- To learn how the parts fit together, see [Architecture](architecture.md).
- To look up an endpoint or a setting, see the [API reference](reference/api.md) and [Configuration](reference/configuration.md).
