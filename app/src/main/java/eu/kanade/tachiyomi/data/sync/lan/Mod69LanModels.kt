package eu.kanade.tachiyomi.data.sync.lan

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Base64

// KMK -->
/** A device of the group. [synced] is 0 until the two libraries were put together once. */
@Serializable
data class Mod69LanDevice(
    val id: String,
    val name: String,
    val addresses: List<String> = emptyList(),
    val port: Int = 0,
    val synced: Long = 0,
)

/** What the QR code holds: the key of the group and where the device that shows it can be reached. */
internal class Mod69LanCode(val key: ByteArray, val port: Int, val addresses: List<String>) {

    override fun toString(): String =
        listOf(PREFIX, Base64.getUrlEncoder().withoutPadding().encodeToString(key), port, addresses.joinToString(","))
            .joinToString("|")

    companion object {
        private const val PREFIX = "K69"
        const val KEY_BYTES = 32

        fun read(text: String): Mod69LanCode? {
            val parts = text.trim().split("|")
            if (parts.size != 4 || parts[0] != PREFIX) return null
            val key = runCatching { Base64.getUrlDecoder().decode(parts[1]) }.getOrNull()
                ?.takeIf { it.size == KEY_BYTES } ?: return null
            val port = parts[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val addresses = parts[3].split(",").filter { it.isNotBlank() }.ifEmpty { return null }
            return Mod69LanCode(key, port, addresses)
        }
    }
}

/** One question or answer: what it is, who sends it, which devices it knows, and sometimes a library. */
internal class Mod69LanMessage(val kind: Kind, val head: Head, val body: ByteArray = ByteArray(0)) {

    enum class Kind { HELLO, PULL, PUSH, OK, BUSY, FAILED }

    @Serializable
    data class Head(val me: Mod69LanDevice, val others: List<Mod69LanDevice> = emptyList())

    fun toBytes(): ByteArray = ByteArrayOutputStream(body.size + 512).also { bytes ->
        val text = json.encodeToString(Head.serializer(), head).toByteArray()
        DataOutputStream(bytes).run {
            writeByte(kind.ordinal)
            writeInt(text.size)
            write(text)
            write(body)
        }
    }.toByteArray()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun read(bytes: ByteArray): Mod69LanMessage = DataInputStream(bytes.inputStream()).run {
            val kind = Kind.entries[readUnsignedByte()]
            val size = readInt()
            require(size in 0..available()) { "Broken message" }
            val text = ByteArray(size).also(::readFully).decodeToString()
            Mod69LanMessage(kind, json.decodeFromString(Head.serializer(), text), readBytes())
        }
    }
}

/**
 * Entries name their categories by order number, and two devices use the same numbers for different categories.
 * Gives the categories of this backup the numbers they have in [own]; the ones [own] lacks get free numbers.
 */
internal fun Backup.mod69WithCategoryNumbersOf(own: List<BackupCategory>): Backup {
    val ownNumbers = own.associate { it.name to it.order }
    var free = (own.maxOfOrNull { it.order } ?: 0L) + 1
    val sorted = backupCategories.sortedBy { it.order }
    val renumbered = sorted.map {
        BackupCategory(it.name, ownNumbers[it.name] ?: free++, it.id, it.flags, it.hidden)
    }
    val numbers = sorted.mapIndexed { i, old -> old.order to renumbered[i].order }.toMap()
    backupManga.forEach { manga -> manga.categories = manga.categories.mapNotNull { numbers[it] } }
    return copy(backupCategories = renumbered)
}

private val BackupManga.key get() = source to url

/**
 * The first time two devices meet, nothing may disappear: an entry that only one of them removed long ago stays.
 * It gets a newer time than the removal, so it also wins on every other device.
 */
internal fun mod69KeepAll(first: Backup, second: Backup) {
    val others = second.backupManga.associateBy { it.key }
    first.backupManga.forEach { one ->
        val other = others[one.key] ?: return@forEach
        if (one.favorite == other.favorite) return@forEach
        val (kept, removed) = if (one.favorite) one to other else other to one
        kept.favoriteModifiedAt = maxOf(kept.favoriteModifiedAt ?: 0L, (removed.favoriteModifiedAt ?: 0L) + 1)
    }
}

/** What was read on either device, with the later time and the longer reading time of each chapter. */
internal fun mod69JoinHistory(one: List<BackupHistory>, other: List<BackupHistory>): List<BackupHistory> =
    (one + other).groupBy { it.url }.map { (url, copies) ->
        BackupHistory(url, copies.maxOf { it.lastRead }, copies.maxOf { it.readDuration })
    }
// KMK <--
