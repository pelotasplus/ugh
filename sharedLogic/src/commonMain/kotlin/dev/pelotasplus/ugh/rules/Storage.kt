package dev.pelotasplus.ugh.rules

/** Keeps texts by name. Failures are silent: the game goes on without. */
interface Storage {
    fun load(name: String): String?
    fun save(name: String, text: String)
}
