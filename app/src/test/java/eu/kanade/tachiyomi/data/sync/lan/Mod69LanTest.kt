package eu.kanade.tachiyomi.data.sync.lan

import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.domain.sync.models.SyncSettings
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random

class Mod69LanTest {

    private val key = ByteArray(32) { it.toByte() }

    private fun talk(answerKey: ByteArray, caller: (Mod69LanWire, Socket) -> Unit) {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val answerer = thread {
                runCatching {
                    server.accept().use {
                        val wire = Mod69LanWire.answer(it.getInputStream(), it.getOutputStream(), answerKey)
                        while (true) wire.send(wire.read().reversedArray())
                    }
                }
            }
            Socket(server.inetAddress, server.localPort).use {
                it.soTimeout = 5000
                caller(Mod69LanWire.call(it.getInputStream(), it.getOutputStream(), key), it)
            }
            answerer.join(5000)
        }
    }

    @Test
    fun `small, empty and big messages arrive whole`() = talk(key) { wire, _ ->
        listOf(0, 1, 256 * 1024, 256 * 1024 + 1, 3_000_000).forEach { size ->
            val message = Random(size).nextBytes(size)
            wire.send(message)
            wire.read().contentEquals(message.reversedArray()) shouldBe true
        }
    }

    @Test
    fun `a device with another key gets no answer`() = talk(ByteArray(32)) { wire, _ ->
        wire.send("hello".toByteArray())
        shouldThrowAny { wire.read() }
    }

    @Test
    fun `a changed message is refused`() = talk(key) { wire, socket ->
        socket.getOutputStream().write(byteArrayOf(1, 0, 0, 0, 20) + ByteArray(20))
        shouldThrowAny { wire.read() }
    }

    @Test
    fun `a message keeps its parts`() {
        val me = Mod69LanDevice("id", "Gör's | tablet", listOf("192.168.1.2"), 46969)
        val read = Mod69LanMessage.read(
            Mod69LanMessage(Mod69LanMessage.Kind.PUSH, Mod69LanMessage.Head(me, listOf(me)), byteArrayOf(1, 2, 3)).toBytes(),
        )
        read.kind shouldBe Mod69LanMessage.Kind.PUSH
        read.head shouldBe Mod69LanMessage.Head(me, listOf(me))
        read.body.toList() shouldContainExactly listOf<Byte>(1, 2, 3)
    }

    @Test
    fun `the QR code can be read back and other codes are refused`() {
        val code = Mod69LanCode.read(Mod69LanCode(key, 46969, listOf("192.168.1.2", "10.0.0.3")).toString() + "\n")!!
        code.key.contentEquals(key) shouldBe true
        code.port shouldBe 46969
        code.addresses shouldContainExactly listOf("192.168.1.2", "10.0.0.3")
        listOf("", "https://example.com", "K69|abc|1|10.0.0.1", "K69|||").forEach { Mod69LanCode.read(it) shouldBe null }
    }

    private val service = Mod69LanSyncService(
        mockk(),
        Json,
        mockk<SyncPreferences> {
            every { uniqueDeviceID() } returns "device"
            every { getSyncSettings() } returns SyncSettings()
        },
    )

    private fun entry(url: String, favorite: Boolean = true, changed: Long = 100, category: Long? = null, version: Long = 1) =
        BackupManga(source = 1, url = url, title = url).apply {
            this.favorite = favorite
            this.version = version
            favoriteModifiedAt = changed
            categories = listOfNotNull(category)
        }

    private fun Backup.categoryNamesOf(url: String): List<String> {
        val numbers = backupManga.first { it.url == url }.categories
        return numbers.map { number -> backupCategories.single { it.order == number }.name }
    }

    @Test
    fun `different categories with the same number stay apart`() {
        val phone = Backup(listOf(entry("/a", category = 1)), listOf(BackupCategory("Reading", 1), BackupCategory("Done", 2)))
        val tablet = Backup(
            listOf(entry("/b", category = 1), entry("/c", category = 2)),
            listOf(BackupCategory("Later", 1), BackupCategory("Reading", 2)),
        )
        val merged = service.merge(phone, tablet, true)
        merged.backupCategories.map { it.name } shouldContainExactlyInAnyOrder listOf("Reading", "Done", "Later")
        merged.categoryNamesOf("/a") shouldContainExactly listOf("Reading")
        merged.categoryNamesOf("/b") shouldContainExactly listOf("Later")
        merged.categoryNamesOf("/c") shouldContainExactly listOf("Reading")
    }

    @Test
    fun `the first sync removes nothing, later ones follow the last change`() {
        fun phone() = Backup(listOf(entry("/a", changed = 100)))
        fun tablet() = Backup(listOf(entry("/a", favorite = false, changed = 200, version = 5)))

        val first = service.merge(phone(), tablet(), true)
        first.backupManga.single().favorite shouldBe true
        // and the tablet, which merges once more with its own library, doesn't bring the removal back
        service.merge(first, tablet(), false).backupManga.single().favorite shouldBe true

        service.merge(phone(), tablet(), false).backupManga.single().favorite shouldBe false
    }

    @Test
    fun `chapters and history read on either device are kept`() {
        fun chapter(number: Int, read: Boolean, version: Long) =
            BackupChapter(url = "/$number", name = "$number").apply {
                this.read = read
                this.version = version
            }
        val phone = entry("/a", version = 3).apply {
            chapters = listOf(chapter(1, true, 2), chapter(2, false, 1))
            history = listOf(BackupHistory("/1", 1000, 50))
        }
        val tablet = entry("/a", version = 2).apply {
            chapters = listOf(chapter(1, false, 1), chapter(2, true, 2))
            history = listOf(BackupHistory("/2", 2000, 60), BackupHistory("/1", 500, 70))
        }
        val merged = service.merge(Backup(listOf(phone)), Backup(listOf(tablet)), false).backupManga.single()
        merged.chapters.map { it.read } shouldContainExactly listOf(true, true)
        merged.history shouldContainExactlyInAnyOrder listOf(BackupHistory("/1", 1000, 70), BackupHistory("/2", 2000, 60))
    }
}
