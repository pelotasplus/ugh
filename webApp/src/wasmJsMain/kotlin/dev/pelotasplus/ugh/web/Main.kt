@file:OptIn(ExperimentalWasmJsInterop::class)

package dev.pelotasplus.ugh.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.browser.window
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.files.FileReader
import org.w3c.files.get
import org.w3c.xhr.ARRAYBUFFER
import org.w3c.xhr.XMLHttpRequest
import org.w3c.xhr.XMLHttpRequestResponseType
import dev.pelotasplus.ugh.data.UghImporter
import dev.pelotasplus.ugh.rules.Opening
import dev.pelotasplus.ugh.ui.App
import dev.pelotasplus.ugh.ui.Session
import dev.pelotasplus.ugh.rules.Storage

fun main() = findGame(UghImporter.FILE_NAMES, ::start)

@OptIn(ExperimentalComposeUiApi::class)
private fun start(gameFile: ByteArray?) {
    val session = Session()
    fun show() {
        val screen = document.createElement("div") as HTMLElement
        screen.style.width = "100%"
        screen.style.height = "100%"
        document.body!!.appendChild(screen)
        var isShown by mutableStateOf(true)
        // Browsers allow no sound before the player's first key or click.
        ComposeViewport(screen) { if (isShown) App(gameFile, pickFile = ::pickFile, session = session, opening = Opening.WAITS, storage = BrowserStorage) }
        withCanvas { canvas ->
            canvas.focus()
            // Browsers take the graphics away from tabs in the background, and Compose would stay blank for good.
            canvas.addEventListener("webglcontextlost", {
                isShown = false
                whenVisible {
                    screen.remove()
                    show()
                }
            })
        }
    }
    show()
}

/** Browsers can refuse it, for example in a private window. */
private object BrowserStorage : Storage {
    override fun load(name: String): String? = runCatching { window.localStorage.getItem("ugh.$name") }.getOrNull()

    override fun save(name: String, text: String) {
        runCatching { window.localStorage.setItem("ugh.$name", text) }
    }
}

private fun whenVisible(action: () -> Unit) {
    if (!isHidden()) return action()
    // Stays registered: Kotlin does not promise that a listener can be removed again.
    var isDone = false
    document.addEventListener("visibilitychange", {
        if (!isDone && !isHidden()) {
            isDone = true
            action()
        }
    })
}

private fun isHidden(): Boolean = js("document.hidden")

/** Compose creates its canvas a little later, in a shadow root. */
private fun withCanvas(action: (HTMLElement) -> Unit) {
    val elements = document.querySelectorAll("body *")
    val canvas = (0 until elements.length).firstNotNullOfOrNull {
        (elements.item(it) as? Element)?.shadowRoot?.querySelector("canvas") as? HTMLElement
    }
    if (canvas != null) action(canvas) else window.requestAnimationFrame { withCanvas(action) }
}

/** The development server has the game in game-data/ (webpack.config.d); elsewhere this finds nothing. */
private fun findGame(names: List<String>, onDone: (ByteArray?) -> Unit) {
    val name = names.firstOrNull() ?: return onDone(null)
    val request = XMLHttpRequest()
    request.open("GET", "game-data/$name")
    request.responseType = XMLHttpRequestResponseType.ARRAYBUFFER
    request.onload = {
        val file = if (request.status.toInt() == 200) (request.response as ArrayBuffer).toByteArray() else null
        // Some servers answer a missing file with their start page.
        if (file != null && UghImporter.isDosProgram(file)) onDone(file) else findGame(names.drop(1), onDone)
    }
    request.onerror = { onDone(null) }
    request.send()
}

/** The file is read in the browser and sent nowhere. */
private fun pickFile(onFile: (ByteArray?) -> Unit) {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.onchange = {
        input.files?.get(0)?.let { file ->
            val reader = FileReader()
            reader.onload = { onFile((reader.result as ArrayBuffer).toByteArray()) }
            reader.onerror = { onFile(null) }
            reader.readAsArrayBuffer(file)
        }
    }
    input.click()
}

private fun ArrayBuffer.toByteArray(): ByteArray = Int8Array(this).let { a -> ByteArray(a.length) { a[it] } }
