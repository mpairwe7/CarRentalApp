package me.mpairwelauben.rental.server

import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.http.HttpHeaders
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import me.mpairwelauben.rental.shared.AvailabilityChanged
import me.mpairwelauben.rental.shared.BookRequest
import me.mpairwelauben.rental.shared.BookResult
import me.mpairwelauben.rental.shared.Booking
import me.mpairwelauben.rental.shared.BookingProblem
import me.mpairwelauben.rental.shared.BookingStatus
import me.mpairwelauben.rental.shared.CancelResult
import me.mpairwelauben.rental.shared.InMemoryRentalBackend
import me.mpairwelauben.rental.shared.PlacedBooking
import me.mpairwelauben.rental.shared.RentalJson

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port, host = "0.0.0.0") { module() }.start(wait = true)
}

fun Application.module(
    backend: InMemoryRentalBackend = InMemoryRentalBackend(
        clock = System::currentTimeMillis,
        today = { LocalDate.now().toEpochDay() },
        newId = { UUID.randomUUID().toString() },
        newToken = { UUID.randomUUID().toString() },
        holdWindowMillis = (System.getenv("HOLD_WINDOW_SECONDS")?.toLongOrNull() ?: 600) * 1_000,
    ),
    simulateDeposits: Boolean = true,
    sweepHolds: Boolean = true,
) {
    install(ContentNegotiation) { json(RentalJson) }
    install(WebSockets)
    val appScope: CoroutineScope = this
    if (sweepHolds) {
        // Tells live screens about cars freed by expired holds; availability already ignores them.
        launch {
            while (true) {
                delay(30_000)
                backend.expireStaleHolds()
            }
        }
    }

    routing {
        get("/health") { call.respondText("ok") }

        get("/cars") { call.respond(backend.fleet()) }

        post("/bookings") {
            when (val result = backend.book(call.receive<BookRequest>())) {
                is BookResult.Booked -> {
                    if (result.created && simulateDeposits) appScope.confirmDepositLater(backend, result.booking)
                    call.respond(
                        if (result.created) HttpStatusCode.Created else HttpStatusCode.OK,
                        PlacedBooking(result.booking, result.accessToken),
                    )
                }
                is BookResult.Rejected -> {
                    val status = when (result.problem.reason) {
                        BookingProblem.Reason.CAR_UNAVAILABLE, BookingProblem.Reason.KEY_REUSED -> HttpStatusCode.Conflict
                        BookingProblem.Reason.INVALID_BOOKING -> HttpStatusCode.UnprocessableEntity
                    }
                    call.respond(status, result.problem)
                }
            }
        }

        post("/bookings/{id}/cancel") {
            when (val result = backend.cancel(call.parameters["id"].orEmpty(), call.bearerToken())) {
                is CancelResult.Cancelled -> call.respond(result.booking)
                is CancelResult.TooLate -> call.respond(HttpStatusCode.Conflict, result.booking)
                CancelResult.NotFound -> call.respond(HttpStatusCode.NotFound)
            }
        }

        get("/bookings/{id}") {
            val booking = backend.booking(call.parameters["id"].orEmpty(), call.bearerToken())
            if (booking == null) call.respond(HttpStatusCode.NotFound) else call.respond(booking)
        }

        webSocket("/availability") {
            val forwarding = launch {
                // Subscribe first, then send every car's current bookings, so no change slips in between. Changes
                // queued while the snapshot was read may be older than it, so only newer versions are sent.
                val lastSent = mutableMapOf<String, Long>()
                backend.updates
                    .onSubscription {
                        val fleet = backend.fleet()
                        fleet.busy.forEach { (carId, busy) -> emit(AvailabilityChanged(carId, busy, fleet.version)) }
                    }
                    .collect { change ->
                        if (change.version <= (lastSent[change.carId] ?: -1)) return@collect
                        lastSent[change.carId] = change.version
                        send(Frame.Text(RentalJson.encodeToString(AvailabilityChanged.serializer(), change)))
                    }
            }
            incoming.consumeEach { }
            forwarding.cancel()
        }
    }
}

/**
 * Stands in for the mobile-money provider in the demo: the deposit "clears" a few seconds after booking.
 * Numbers ending in 000 decline, and numbers ending in 999 never answer, so the hold expires; both free the car.
 */
private fun CoroutineScope.confirmDepositLater(backend: InMemoryRentalBackend, booking: Booking) {
    launch {
        delay(5_000)
        if (booking.payer.endsWith("999")) return@launch // never answers the prompt, so the hold expires
        val outcome = if (booking.payer.endsWith("000")) BookingStatus.DEPOSIT_FAILED else BookingStatus.CONFIRMED
        backend.advance(booking.id, outcome)
    }
}

/** The token from `Authorization: Bearer <token>`, or null. */
private fun ApplicationCall.bearerToken(): String? =
    request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")?.trim()?.takeIf { it.isNotEmpty() }
