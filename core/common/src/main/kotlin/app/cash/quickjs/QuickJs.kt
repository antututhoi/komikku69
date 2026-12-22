package app.cash.quickjs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.Closeable
import com.dokar.quickjs.QuickJs as DokarQuickJs

// KMK --> 69 mod CMP-OT-2: the app now uses quickjs-kt (for the novel plugins). Manga extensions still call
// app.cash.quickjs.QuickJs, so this keeps that API on top of it. From Tsundoku (Apache-2.0).
class QuickJs private constructor(private val delegate: DokarQuickJs) : Closeable {

    fun evaluate(script: String): Any? = runBlocking(Dispatchers.Default) {
        legacy(delegate.evaluate<Any?>(script))
    }

    fun evaluate(script: String, fileName: String): Any? = runBlocking(Dispatchers.Default) {
        legacy(delegate.evaluate<Any?>(script, fileName))
    }

    fun compile(sourceCode: String, fileName: String): ByteArray = delegate.compile(sourceCode, fileName)

    fun execute(bytecode: ByteArray): Any? = runBlocking(Dispatchers.Default) {
        legacy(delegate.evaluate<Any?>(bytecode))
    }

    /**
     * The old engine gave whole numbers as Int and arrays as Object[], this one gives Long and List.
     * Extensions cast to the old types, so results are turned back into them.
     */
    private fun legacy(value: Any?): Any? = when (value) {
        is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else value.toDouble()
        is List<*> -> Array(value.size) { legacy(value[it]) }
        is Unit -> null
        else -> value
    }

    override fun close() = delegate.close()

    companion object {
        @JvmStatic
        fun create(): QuickJs = QuickJs(DokarQuickJs.create(Dispatchers.Default))
    }
}
// KMK <--
