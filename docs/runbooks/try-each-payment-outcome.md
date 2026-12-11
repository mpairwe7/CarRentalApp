# Try each payment outcome

Use this runbook to see how the app or the API behaves when a deposit is approved, declined or never answered, and when a booking is cancelled.

The demo server decides the outcome from the last three digits of the payer's number. [Configuration](../reference/configuration.md#the-simulated-deposit) has the table.

## Start the server with a short hold

A hold lasts 10 minutes by default. To see a hold expire without the wait, start the server with a 60-second hold.

```bash
HOLD_WINDOW_SECONDS=60 ./gradlew :server:run
```

## Get each outcome

Book a car with one of these numbers, in the app or with the request in [Set up the project](../setup.md#book-a-car).

With the API, give each booking its own `idempotencyKey`, such as `outcome-1`, `outcome-2` and `outcome-3`. A key that comes back with another phone number is refused with `KEY_REUSED`. Also book a different car for each outcome, or cancel the earlier booking first. A car stays taken while a booking holds it.

| To see | Use a number such as | What happens |
|---|---|---|
| An approved deposit | `0772 123456` | After 5 seconds the booking is `CONFIRMED`. The app shows **Booked. See you at pickup**. |
| A declined deposit | `0772 123000` | After 5 seconds the booking is `DEPOSIT_FAILED` and the car is free. The app shows **The payment was declined and the car was released**. |
| A prompt that nobody approves | `0772 123999` | When the hold window passes, the booking is `EXPIRED` and the car is free. The app shows that the payment wasn't approved in time and that no money was taken. |

## Cancel a booking

- **While the deposit is pending.** Use a number that ends in `999`, so that the booking stays pending. In the app, tap **Cancel booking** and confirm.
- **After the deposit is approved.** Book with a pickup day after today. Wait for **Booked. See you at pickup**, then cancel.
- **When it is too late.** Book with today as the pickup day and wait for the confirmation. The server refuses the cancellation with `409`, and the app says to contact the branch.

With the API, send the cancellation yourself.

```bash
curl -i -X POST http://localhost:8080/bookings/$ID/cancel -H "Authorization: Bearer $TOKEN"
```

## Check that the car is free again

```bash
curl http://localhost:8080/cars
```

The `busy` list of the car is empty after a declined deposit, an expired hold or a cancellation.
In the app, the fleet screen marks the car as available again. After an expired hold, an open fleet screen can take up to 30 seconds to change, because the server announces freed cars every 30 seconds.
