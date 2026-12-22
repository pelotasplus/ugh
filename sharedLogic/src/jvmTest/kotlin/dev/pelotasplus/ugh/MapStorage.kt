package dev.pelotasplus.ugh

import dev.pelotasplus.ugh.rules.Storage

class MapStorage(vararg texts: Pair<String, String>) : Storage {
    val texts = mutableMapOf(*texts)
    override fun load(name: String) = texts[name]
    override fun save(name: String, text: String) {
        texts[name] = text
    }
}
