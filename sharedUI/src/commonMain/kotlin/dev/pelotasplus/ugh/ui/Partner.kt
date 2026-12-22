package dev.pelotasplus.ugh.ui

import dev.pelotasplus.ugh.rules.Friends
import dev.pelotasplus.ugh.rules.Game
import dev.pelotasplus.ugh.rules.Input
import dev.pelotasplus.ugh.rules.Lockstep

/** Steps [game], and while it is played on two phones keeps both in step. All calls from one thread. */
internal class Stepper(private val game: Game, private val friends: Friends?) {
    private var partner: Partner? = null
    private var partedAt: Long? = null

    init {
        friends?.onMessage = { partner?.receive(it) }
    }

    /** What to tell the player while the other phone keeps the game waiting, or null. */
    val trouble: String? get() = partner?.takeIf { game.pair === it.pair }?.trouble

    /** Asks for [pressed] and steps, if the other phone is ready too. */
    fun step(pressed: (players: Int) -> Input): Boolean {
        val pair = game.pair
        if (pair == null) {
            game.step(pressed(game.players))
            return true
        }
        val p = partner?.takeIf { it.pair === pair } ?: Partner(pair) { friends?.send(it) }.also {
            partner = it
            partedAt = null
        }
        game.step(p.step { pressed(1) } ?: return false)
        p.played(game.checksum)
        return true
    }

    /** Once a frame, after its steps. */
    fun onFrame(nanos: Long) {
        val p = partner ?: return
        if (game.isSearching) {
            partner = null
            return
        }
        p.onFrame(nanos)
        // The other one may still need our last keys.
        if (game.pair == null) {
            val since = partedAt ?: nanos.also { partedAt = it }
            if (nanos - since > PARTING) leave()
        }
    }

    /** Goes on alone. */
    fun part() {
        game.part()
        leave()
    }

    private fun leave() {
        friends?.stop()
        partner = null
        partedAt = null
    }

    private companion object {
        const val PARTING = 2_000_000_000L
    }
}

/** The other phone of a [pair]: exchanges keys through [send], and checksums, to notice when the games differ. */
internal class Partner(val pair: Friends.Plays, private val send: (ByteArray) -> Unit) {
    private val lockstep = Lockstep(pair.me, pair.delay)
    private var now = 0L
    private var sentAt = 0L
    private var hasNews = true
    private var waitsSince: Long? = null
    private val ours = mutableMapOf<Int, Int>()
    private val theirs = mutableMapOf<Int, Int>()

    var isDifferent = false
        private set

    val trouble: String?
        get() = when {
            isDifferent -> "THE PHONES DO NOT AGREE ANY MORE"
            waitsSince.let { it != null && now - it > PATIENCE } -> "WAITING FOR ${pair.name}..."
            else -> null
        }

    /** The next step for the game, or null to wait. */
    fun step(pressed: () -> Input): Input? {
        val input = if (isDifferent) null else lockstep.step(pressed)
        if (input == null) {
            if (waitsSince == null) waitsSince = now
        } else {
            waitsSince = null
            hasNews = true
        }
        return input
    }

    /** After each step, with the game's checksum. */
    fun played(checksum: Int) {
        if (lockstep.steps % CHECK_STEPS != 0) return
        ours[lockstep.steps] = checksum
        send(byteArrayOf(CHECK) + bytes(lockstep.steps) + bytes(checksum))
        compare()
    }

    fun onFrame(nanos: Long) {
        now = nanos
        if (hasNews || now - sentAt >= RESEND) {
            send(lockstep.message())
            sentAt = now
            hasNews = false
        }
    }

    fun receive(message: ByteArray) {
        when (message.firstOrNull()) {
            Lockstep.KIND -> lockstep.receive(message)
            CHECK -> if (message.size == 9) {
                theirs[int(message, 1)] = int(message, 5)
                compare()
            }
        }
    }

    private fun compare() {
        for (step in ours.keys intersect theirs.keys) if (ours.remove(step) != theirs.remove(step)) isDifferent = true
    }

    private companion object {
        const val CHECK = 'S'.code.toByte()
        const val CHECK_STEPS = 70
        const val RESEND = 100_000_000L
        const val PATIENCE = 1_000_000_000L

        fun bytes(v: Int) = ByteArray(4) { (v shr 24 - 8 * it).toByte() }
        fun int(b: ByteArray, at: Int) = (0..3).fold(0) { v, i -> v shl 8 or (b[at + i].toInt() and 0xFF) }
    }
}
