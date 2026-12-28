package eu.kanade.tachiyomi.data.sync.lan

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// KMK -->
/**
 * 69 mod FRK-23: one encrypted talk between two paired devices.
 *
 * Both sides know the key of the group from the QR code; it is never sent. Each talk has its own keys, made from the
 * group key and a random number of each side, so a recorded talk can't be played again. A message is cut into pieces,
 * and each piece is sealed with AES-GCM and its number: a changed, lost or swapped piece ends the talk.
 */
internal class Mod69LanWire private constructor(
    private val input: DataInputStream,
    private val output: DataOutputStream,
    private val sendKey: SecretKeySpec,
    private val readKey: SecretKeySpec,
) {
    private var sent = 0L
    private var read = 0L

    fun send(message: ByteArray) {
        var start = 0
        do {
            val size = minOf(PIECE, message.size - start)
            val isLast = start + size == message.size
            val sealed = cipher(Cipher.ENCRYPT_MODE, sendKey, sent++, isLast).doFinal(message, start, size)
            output.writeBoolean(isLast)
            output.writeInt(sealed.size)
            output.write(sealed)
            start += size
        } while (!isLast)
        output.flush()
    }

    fun read(): ByteArray {
        val message = ByteArrayOutputStream()
        while (true) {
            val isLast = input.readBoolean()
            val size = input.readInt()
            if (size !in TAG_BYTES..PIECE + TAG_BYTES) throw IOException("Broken message")
            val sealed = ByteArray(size).also(input::readFully)
            message.write(cipher(Cipher.DECRYPT_MODE, readKey, read++, isLast).doFinal(sealed))
            if (message.size() > MAX_MESSAGE) throw IOException("Message too big")
            if (isLast) return message.toByteArray()
        }
    }

    private fun cipher(mode: Int, key: SecretKeySpec, number: Long, isLast: Boolean): Cipher {
        val nonce = ByteArray(12)
        for (i in 0 until 8) nonce[11 - i] = (number ushr (8 * i)).toByte()
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BYTES * 8, nonce))
            updateAAD(byteArrayOf(if (isLast) 1 else 0))
        }
    }

    companion object {
        private const val PIECE = 256 * 1024
        private const val TAG_BYTES = 16
        private const val MAX_MESSAGE = 200 * 1024 * 1024
        private const val RANDOM_BYTES = 16
        private val HELLO = "K69LAN1\n".toByteArray()

        /** The side that starts the talk. */
        fun call(input: InputStream, output: OutputStream, key: ByteArray): Mod69LanWire {
            val mine = randomBytes(RANDOM_BYTES)
            output.write(HELLO + mine)
            output.flush()
            val data = DataInputStream(input)
            val theirs = ByteArray(RANDOM_BYTES).also(data::readFully)
            return Mod69LanWire(
                data,
                DataOutputStream(output),
                sendKey = SecretKeySpec(hmac(key, "caller".toByteArray(), mine, theirs), "AES"),
                readKey = SecretKeySpec(hmac(key, "answerer".toByteArray(), mine, theirs), "AES"),
            )
        }

        /** The side that is called. */
        fun answer(input: InputStream, output: OutputStream, key: ByteArray): Mod69LanWire {
            val data = DataInputStream(input)
            val hello = ByteArray(HELLO.size).also(data::readFully)
            if (!hello.contentEquals(HELLO)) throw IOException("Not a 69-Komikku device")
            val theirs = ByteArray(RANDOM_BYTES).also(data::readFully)
            val mine = randomBytes(RANDOM_BYTES)
            output.write(mine)
            output.flush()
            return Mod69LanWire(
                data,
                DataOutputStream(output),
                sendKey = SecretKeySpec(hmac(key, "answerer".toByteArray(), theirs, mine), "AES"),
                readKey = SecretKeySpec(hmac(key, "caller".toByteArray(), theirs, mine), "AES"),
            )
        }

        fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }

        fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            parts.forEach(mac::update)
            return mac.doFinal()
        }

        /** A short public name of the group, to find its devices on the Wi-Fi. The key can't be found from it. */
        fun groupTag(key: ByteArray): String =
            hmac(MessageDigest.getInstance("SHA-256").digest(key), "tag".toByteArray())
                .take(6).joinToString("") { "%02x".format(it) }
    }
}
// KMK <--
