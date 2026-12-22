package dev.pelotasplus.ugh.android

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import dev.pelotasplus.ugh.rules.Difficulty
import dev.pelotasplus.ugh.rules.Friends
import dev.pelotasplus.ugh.rules.Together
import dev.pelotasplus.ugh.rules.Wish
import kotlin.random.Random

/**
 * Google's Nearby Connections. Both phones do the same: they show themselves and look around, and the lower of two
 * random numbers calls. [permit] asks the player for permissions, [onActive] tells when it starts and ends.
 */
class NearbyFriends(
    private val context: Context,
    private val permit: (List<String>, onAnswer: (Boolean) -> Unit) -> Unit,
    private val onActive: (Boolean) -> Unit,
) : Friends {
    override var state: Friends.State = Friends.Looks()
        private set
    override var onMessage: (ByteArray) -> Unit = {}

    private val client = Nearby.getConnectionsClient(context)
    private val handler = Handler(Looper.getMainLooper())
    private val service = context.packageName

    /** What a phone tells about itself while it looks. */
    private class Card(val id: Int, val wish: Wish, val name: String) {
        override fun toString() = "$VERSION $id ${wish.level} ${wish.difficulty} $name"

        companion object {
            /** Null for one of another version. */
            fun parse(text: String): Card? {
                val words = text.split(' ', limit = 5)
                if (words.size < 5 || words[0] != VERSION) return null
                val difficulty = Difficulty.entries.find { it.name == words[3] } ?: return null
                return Card(words[1].toIntOrNull() ?: return null, Wish(words[2].toIntOrNull() ?: return null, difficulty), words[4])
            }
        }
    }

    private var own: Card? = null // null: not active
    private var asking: Pair<String, Card>? = null // the phone that called or that we called, until both answered
    private var endpoint: String? = null // connected
    private var friend: Int? = null // the one we play with, connected or lost
    private val refused = mutableSetOf<Int>()

    override fun search(wish: Wish) {
        stop()
        val name = Settings.Global.getString(context.contentResolver, "device_name")?.takeIf { it.isNotBlank() } ?: Build.MODEL
        val card = Card(Random.nextInt(1, Int.MAX_VALUE), wish, name.take(NAME_LENGTH))
        own = card
        state = Friends.Looks()
        onActive(true)
        permit(PERMISSIONS) { isAllowed ->
            if (own !== card) return@permit
            if (isAllowed) look() else state = Friends.Looks("NO PERMISSION TO LOOK FOR PHONES")
        }
    }

    override fun answer(yes: Boolean) {
        val (id, card) = asking ?: return
        if (yes) {
            state = Friends.Waits(card.name)
            accept(id)
        } else {
            refused += card.id
            client.rejectConnection(id)
            lookAgain()
        }
    }

    override fun stop() {
        if (own == null) return
        own = null
        asking = null
        endpoint = null
        friend = null
        refused.clear()
        handler.removeCallbacksAndMessages(null)
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        onActive(false)
    }

    override fun send(message: ByteArray) {
        endpoint?.let { client.sendPayload(it, Payload.fromBytes(message)) }
    }

    private fun look() {
        val card = own ?: return
        if (endpoint != null || asking != null) return
        client.stopAdvertising()
        client.stopDiscovery()
        val strategy = Strategy.P2P_POINT_TO_POINT
        client.startAdvertising(card.toString(), service, connection, AdvertisingOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { if (own === card) onNoRadio("advertise", it) }
        client.startDiscovery(service, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnSuccessListener { if (own === card && asking == null && friend == null) state = Friends.Looks() }
            .addOnFailureListener { if (own === card) onNoRadio("discover", it) }
    }

    private fun onNoRadio(what: String, e: Exception) {
        Log.w(TAG, "$what failed", e)
        if (asking != null || endpoint != null) return
        if (friend == null) state = Friends.Looks(
            when ((e as? ApiException)?.statusCode) {
                CommonStatusCodes.API_NOT_CONNECTED -> "THIS NEEDS GOOGLE PLAY SERVICES"
                else -> if (Build.VERSION.SDK_INT > 32) "TURN ON BLUETOOTH AND WI-FI" else "TURN ON BLUETOOTH AND LOCATION"
            },
        )
        lookAgain(keepState = true)
    }

    private fun lookAgain(keepState: Boolean = false) {
        asking = null
        if (friend == null && !keepState) state = Friends.Looks()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(::look, RETRY_MS)
    }

    private fun accept(id: String) {
        client.acceptConnection(id, payloads).addOnFailureListener {
            Log.w(TAG, "accept failed", it)
            if (asking?.first == id) lookAgain()
        }
    }

    /** Once we have a friend only that one will do. */
    private fun isWelcome(card: Card) = friend?.let { it == card.id } ?: (card.id !in refused)

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(id: String, info: DiscoveredEndpointInfo) {
            val own = own ?: return
            val other = Card.parse(info.endpointName)
            if (other == null) {
                if (friend == null && asking == null) state = Friends.Looks("THE OTHER PHONE HAS ANOTHER VERSION")
                return
            }
            Log.i(TAG, "found $id ${other.id}, own ${own.id}")
            if (own.id >= other.id || !isWelcome(other) || asking != null || endpoint != null) return
            client.requestConnection(own.toString(), id, connection).addOnFailureListener {
                Log.w(TAG, "call failed", it)
                if (this@NearbyFriends.own === own && asking == null && endpoint == null) lookAgain()
            }
        }

        override fun onEndpointLost(id: String) = Unit
    }

    private val connection = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(id: String, info: ConnectionInfo) {
            val other = Card.parse(info.endpointName)
            if (own == null || other == null || !isWelcome(other) || asking != null || endpoint != null) {
                client.rejectConnection(id)
                return
            }
            handler.removeCallbacksAndMessages(null)
            asking = id to other
            if (friend != null) accept(id) else state = Friends.Asks(other.name)
        }

        override fun onConnectionResult(id: String, result: ConnectionResolution) {
            Log.i(TAG, "result $id ${result.status}")
            val own = own ?: return
            val other = asking?.takeIf { it.first == id }?.second ?: return
            if (!result.status.isSuccess) {
                val isNo = result.status.statusCode == ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED
                if (isNo && friend == null) refused += other.id
                return lookAgain()
            }
            asking = null
            endpoint = id
            client.stopAdvertising()
            client.stopDiscovery()
            if (friend != null) return
            friend = other.id
            val together = Together(
                maxOf(own.wish.level, other.wish.level), minOf(own.wish.difficulty, other.wish.difficulty), seed = minOf(own.id, other.id),
            )
            state = Friends.Plays(other.name, if (own.id < other.id) 0 else 1, together, DELAY)
        }

        override fun onDisconnected(id: String) {
            Log.i(TAG, "disconnected $id")
            if (own == null) return
            if (id == endpoint) {
                endpoint = null
                look()
            } else if (id == asking?.first) {
                lookAgain()
            }
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(id: String, payload: Payload) {
            if (id == endpoint) payload.asBytes()?.let { onMessage(it) }
        }

        override fun onPayloadTransferUpdate(id: String, update: PayloadTransferUpdate) = Unit
    }

    private companion object {
        const val TAG = "UghNearby"

        /** Goes up whenever two versions would not play the same game. */
        const val VERSION = "ugh1"
        const val RETRY_MS = 1000L
        const val NAME_LENGTH = 30

        /** In steps, about 1/17 s: what the way to the other phone may take. */
        const val DELAY = 4

        private val LOCATION = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        val PERMISSIONS = when {
            Build.VERSION.SDK_INT < 31 -> LOCATION
            else -> (if (Build.VERSION.SDK_INT < 33) LOCATION else listOf(Manifest.permission.NEARBY_WIFI_DEVICES)) +
                listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
}
