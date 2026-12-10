package me.mpairwelauben.rental.shared

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json

interface RentalRemote {
    suspend fun fleet(): FleetResponse

    /** Throws [BookingRejected] when the desk refuses the booking, and other exceptions when it can't be reached. */
    suspend fun book(request: BookRequest): PlacedBooking

    suspend fun booking(id: String, accessToken: String): Booking

    /** Asks to cancel the booking. Returns it as it now stands: cancelled, or too late to cancel. */
    suspend fun cancelBooking(id: String, accessToken: String): Booking
}

class ApiException(val status: Int) : Exception("Server answered HTTP $status")

class BookingRejected(val problem: BookingProblem) : Exception(problem.message)

class RentalApi(private val client: HttpClient, private val baseUrl: String) : RentalRemote {

    override suspend fun fleet(): FleetResponse = client.get("$baseUrl/cars").expectOk().body()

    override suspend fun book(request: BookRequest): PlacedBooking {
        val response = client.post("$baseUrl/bookings") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        return when (response.status) {
            HttpStatusCode.Created, HttpStatusCode.OK -> response.body()
            HttpStatusCode.Conflict, HttpStatusCode.UnprocessableEntity -> throw BookingRejected(response.body())
            else -> throw ApiException(response.status.value)
        }
    }

    override suspend fun booking(id: String, accessToken: String): Booking =
        client.get("$baseUrl/bookings/$id") { bearerAuth(accessToken) }.expectOk().body()

    override suspend fun cancelBooking(id: String, accessToken: String): Booking {
        val response = client.post("$baseUrl/bookings/$id/cancel") { bearerAuth(accessToken) }
        return when (response.status) {
            HttpStatusCode.OK, HttpStatusCode.Conflict -> response.body()
            else -> throw ApiException(response.status.value)
        }
    }

    private fun HttpResponse.expectOk() = also { if (it.status != HttpStatusCode.OK) throw ApiException(it.status.value) }
}

fun createRentalHttpClient(engine: HttpClientEngine): HttpClient = HttpClient(engine) {
    install(ContentNegotiation) { json(RentalJson) }
    install(WebSockets)
}

/** The backend as the app sees it, without HTTP. Used by app tests. */
fun InMemoryRentalBackend.asRemote(): RentalRemote = object : RentalRemote {
    override suspend fun fleet() = this@asRemote.fleet()

    override suspend fun book(request: BookRequest): PlacedBooking = when (val result = this@asRemote.book(request)) {
        is BookResult.Booked -> PlacedBooking(result.booking, result.accessToken)
        is BookResult.Rejected -> throw BookingRejected(result.problem)
    }

    override suspend fun booking(id: String, accessToken: String): Booking =
        this@asRemote.booking(id, accessToken) ?: throw ApiException(404)

    override suspend fun cancelBooking(id: String, accessToken: String): Booking = when (val result = cancel(id, accessToken)) {
        is CancelResult.Cancelled -> result.booking
        is CancelResult.TooLate -> result.booking
        CancelResult.NotFound -> throw ApiException(404)
    }
}
