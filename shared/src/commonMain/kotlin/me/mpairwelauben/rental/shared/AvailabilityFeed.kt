package me.mpairwelauben.rental.shared

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.serialization.SerializationException

sealed interface ConnectionState {
    data object Connecting : ConnectionState
    data object Live : ConnectionState
    data class Offline(val retryInMillis: Long) : ConnectionState
}

sealed interface FeedUpdate {
    data class Connection(val state: ConnectionState) : FeedUpdate
    data class Availability(val change: AvailabilityChanged) : FeedUpdate
}

class AvailabilityFeed(
    private val client: HttpClient,
    private val url: String,
    private val delayFor: (attempt: Int) -> Long = { backoffDelayMillis(it) },
) {
    /**
     * Streams which days each car is taken, reconnecting with backoff until the collector stops. The server
     * sends every car's bookings on each connect, so a reconnect always ends up with the full picture.
     */
    fun connect(): Flow<FeedUpdate> = channelFlow {
        var attempt = 0
        while (true) {
            send(FeedUpdate.Connection(ConnectionState.Connecting))
            try {
                client.webSocket(url) {
                    attempt = 0
                    this@channelFlow.send(FeedUpdate.Connection(ConnectionState.Live))
                    for (frame in incoming) {
                        if (frame !is Frame.Text) continue
                        val change = try {
                            RentalJson.decodeFromString(AvailabilityChanged.serializer(), frame.readText())
                        } catch (e: SerializationException) {
                            continue
                        }
                        this@channelFlow.send(FeedUpdate.Availability(change))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Dropped or refused: back off and reconnect below.
            }
            val wait = delayFor(attempt++)
            send(FeedUpdate.Connection(ConnectionState.Offline(wait)))
            delay(wait)
        }
    }
}
