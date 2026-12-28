package eu.kanade.tachiyomi.data.sync.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.provider.Settings
import androidx.core.content.getSystemService
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.sync.SyncDataJob
import eu.kanade.tachiyomi.data.sync.SyncManager
import exh.log.xLogD
import exh.log.xLogE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// KMK -->
/**
 * 69 mod FRK-23: sync between phones and tablets on the same Wi-Fi, without a cloud.
 *
 * All devices that were paired with one another's QR code are a group with one key. Each of them listens while the app
 * is open (or always, if wanted). The device that syncs asks all others for their library, puts everything together
 * and sends the result to each of them.
 */
object Mod69Lan {

    private const val FIRST_PORT = 46969
    private const val SERVICE_TYPE = "_komikku69._tcp"
    private const val CONNECT_TIME = 2_500
    private const val ANSWER_TIME = 120_000
    private const val QUESTION_TIME = 30_000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store: PreferenceStore by lazy { Injekt.get() }
    private val syncPreferences: SyncPreferences by lazy { Injekt.get() }
    private val protoBuf: ProtoBuf by lazy { Injekt.get() }
    private val json = Json { ignoreUnknownKeys = true }

    // App state: never part of a backup or a sync, because the key opens the library to everybody who has it
    private val keyText by lazy { store.getString(Preference.appStateKey("mod69_lan_key"), "") }

    val devices: Preference<List<Mod69LanDevice>> by lazy {
        store.getObjectFromString(
            Preference.appStateKey("mod69_lan_devices"),
            emptyList(),
            { json.encodeToString(ListSerializer(Mod69LanDevice.serializer()), it) },
            { json.decodeFromString(ListSerializer(Mod69LanDevice.serializer()), it) },
        )
    }

    /** Listen also while the app is closed. */
    val alwaysReachable: Preference<Boolean> by lazy {
        store.getBoolean(Preference.appStateKey("mod69_lan_always"), false)
    }

    private val isOpen = MutableStateFlow(false)
    private val isServed = MutableStateFlow(false)
    private var watcher: Job? = null
    private var closing: Job? = null

    /** The port this device listens on, 0 while it doesn't. */
    val port = MutableStateFlow(0)

    val isOn get() = syncPreferences.syncService.get() == SyncManager.SyncService.MOD69_LAN.value

    private fun key(): ByteArray? = runCatching { Base64.getDecoder().decode(keyText.get()) }.getOrNull()
        ?.takeIf { it.size == Mod69LanCode.KEY_BYTES }

    // region Listening

    fun onAppOpen(context: Context, open: Boolean) {
        closing?.cancel()
        if (open) {
            isOpen.value = true
        } else {
            // A quick look at another app doesn't matter
            closing = scope.launch {
                delay(2.minutes)
                isOpen.value = false
            }
        }
        watch(context.applicationContext)
    }

    /** Called by the service that keeps the app alive. */
    internal fun onServed(context: Context, served: Boolean) {
        isServed.value = served
        watch(context.applicationContext)
    }

    @Synchronized
    private fun watch(context: Context) {
        if (watcher != null) return
        watcher = scope.launch {
            combine(
                syncPreferences.syncService.changes(),
                keyText.changes(),
                alwaysReachable.changes(),
                isOpen,
                isServed,
            ) { service, key, always, open, served ->
                val isWanted = service == SyncManager.SyncService.MOD69_LAN.value && key.isNotEmpty()
                if (open) Mod69LanKeepService.set(context, isWanted && always)
                Triple(isWanted, open || served, key)
            }.distinctUntilChanged().collectLatest { (isWanted, isAlive, _) ->
                if (isWanted && isAlive) listen(context)
            }
        }
    }

    /** Runs until it is cancelled. */
    private suspend fun listen(context: Context) = coroutineScope {
        val key = key() ?: return@coroutineScope
        val server = runCatching { ServerSocket(FIRST_PORT) }.getOrElse {
            runCatching { ServerSocket(0) }.getOrElse { e ->
                xLogE("69 LAN: can't listen", e)
                return@coroutineScope
            }
        }
        val nsd = context.getSystemService<NsdManager>()
        val listener = object : NsdManager.RegistrationListener {
            override fun onRegistrationFailed(info: NsdServiceInfo?, code: Int) = xLogD("69 LAN: no name on the Wi-Fi: %s", code)
            override fun onUnregistrationFailed(info: NsdServiceInfo?, code: Int) = Unit
            override fun onServiceRegistered(info: NsdServiceInfo?) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo?) = Unit
        }
        val room = Semaphore(4)
        try {
            port.value = server.localPort
            runCatching {
                nsd?.registerService(
                    NsdServiceInfo().apply {
                        serviceName = "${Mod69LanWire.groupTag(key)}-${me(context).id.take(8)}"
                        serviceType = SERVICE_TYPE
                        port = server.localPort
                    },
                    NsdManager.PROTOCOL_DNS_SD,
                    listener,
                )
            }
            // accept() can't be cancelled, closing the server below ends it
            launch(Dispatchers.IO) {
                while (isActive) {
                    val socket = try {
                        server.accept()
                    } catch (_: IOException) {
                        break
                    }
                    val from = socket.inetAddress
                    val isNear = from.isSiteLocalAddress || from.isLinkLocalAddress || from.isLoopbackAddress
                    if (!isNear || !room.tryAcquire()) {
                        runCatching { socket.close() }
                        continue
                    }
                    // outside of this job: a talk that has begun may end after the app was closed
                    scope.launch {
                        try {
                            socket.use { answer(context, it, key) }
                        } catch (e: Exception) {
                            xLogD("69 LAN: a talk ended: %s", e.message)
                        } finally {
                            room.release()
                        }
                    }
                }
            }
            awaitCancellation()
        } finally {
            port.value = 0
            runCatching { server.close() }
            runCatching { nsd?.unregisterService(listener) }
        }
    }

    private suspend fun answer(context: Context, socket: Socket, key: ByteArray) {
        socket.soTimeout = QUESTION_TIME
        val wire = Mod69LanWire.answer(socket.getInputStream(), socket.getOutputStream(), key)
        // Opening the first message proves that the other device has the key
        val question = Mod69LanMessage.read(wire.read())
        learn(context, question.head, socket.inetAddress.hostAddress)
        val from = question.head.me

        fun reply(kind: Mod69LanMessage.Kind, body: ByteArray = ByteArray(0)) {
            wire.send(Mod69LanMessage(kind, head(context), body).toBytes())
        }
        when (question.kind) {
            Mod69LanMessage.Kind.HELLO -> reply(Mod69LanMessage.Kind.OK)
            Mod69LanMessage.Kind.PULL -> if (BackupRestoreJob.isRunning(context)) {
                reply(Mod69LanMessage.Kind.BUSY)
            } else {
                reply(Mod69LanMessage.Kind.OK, pack(SyncManager(context).mod69OwnLibrary()))
            }
            Mod69LanMessage.Kind.PUSH -> {
                val result = receiving.withLock {
                    if (BackupRestoreJob.isRunning(context) || SyncDataJob.isRunning(context)) {
                        Mod69LanMessage.Kind.BUSY
                    } else {
                        try {
                            SyncManager(context).mod69Take(unpack(question.body))
                            markSynced(listOf(from.id))
                            Mod69LanMessage.Kind.OK
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            xLogE("69 LAN: can't use the library that was sent", e)
                            Mod69LanMessage.Kind.FAILED
                        }
                    }
                }
                reply(result)
            }
            else -> Unit
        }
    }

    private val receiving = Mutex()

    // endregion

    // region Asking

    class Peer internal constructor(val device: Mod69LanDevice, internal val address: String, internal val port: Int)

    private suspend fun ask(
        context: Context,
        key: ByteArray,
        address: String,
        port: Int,
        kind: Mod69LanMessage.Kind,
        body: ByteArray = ByteArray(0),
    ): Mod69LanMessage = withContext(Dispatchers.IO) {
        open(context, InetAddress.getByName(address), port).use { socket ->
            socket.soTimeout = if (kind == Mod69LanMessage.Kind.HELLO) CONNECT_TIME * 2 else ANSWER_TIME
            val wire = Mod69LanWire.call(socket.getInputStream(), socket.getOutputStream(), key)
            wire.send(Mod69LanMessage(kind, head(context), body).toBytes())
            Mod69LanMessage.read(wire.read()).also { learn(context, it.head, address) }
        }
    }

    /** Goes through the Wi-Fi itself where it can, so a VPN doesn't swallow the connection. */
    private fun open(context: Context, address: InetAddress, port: Int): Socket {
        val target = InetSocketAddress(address, port)
        val connectivity = context.getSystemService<ConnectivityManager>()

        @Suppress("DEPRECATION")
        val network = connectivity?.allNetworks?.firstOrNull { network ->
            val can = connectivity.getNetworkCapabilities(network) ?: return@firstOrNull false
            !can.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                !can.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                connectivity.getLinkProperties(network)?.routes.orEmpty().any { !it.isDefaultRoute && it.matches(address) }
        }
        if (network != null) {
            val socket = network.socketFactory.createSocket()
            try {
                socket.connect(target, CONNECT_TIME)
                return socket
            } catch (e: IOException) {
                runCatching { socket.close() }
                xLogD("69 LAN: not over the Wi-Fi directly: %s", e.message)
            }
        }
        val socket = Socket()
        try {
            socket.connect(target, CONNECT_TIME)
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw e
        }
        return socket
    }

    /** The devices of the group that answer right now: at their last address, or under their name on the Wi-Fi. */
    suspend fun findPeers(context: Context): List<Peer> {
        val key = key() ?: return emptyList()
        if (ownAddresses().isEmpty()) return emptyList()
        val found = mutableMapOf<String, Peer>()
        val ownId = me(context).id

        suspend fun hello(address: String, port: Int) {
            try {
                val device = ask(context, key, address, port, Mod69LanMessage.Kind.HELLO).head.me
                if (device.id != ownId) synchronized(found) { found.getOrPut(device.id) { Peer(device, address, port) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                xLogD("69 LAN: no answer from a known address: %s", e.message)
            }
        }
        coroutineScope {
            devices.get().filter { it.port > 0 }
                .flatMap { device -> device.addresses.map { it to device.port } }
                .distinct()
                .map { (address, port) -> async { hello(address, port) } }
                .awaitAll()
        }
        if (devices.get().any { it.id !in found }) {
            withTimeoutOrNull(5.seconds) {
                val missing = devices.get().mapNotNull { it.id.takeIf { id -> id !in found }?.take(8) }.toMutableSet()
                search(context, Mod69LanWire.groupTag(key), missing) { address, port -> hello(address, port) }
            }
        }
        return found.values.toList()
    }

    private suspend fun search(
        context: Context,
        tag: String,
        missing: MutableSet<String>,
        onFound: suspend (String, Int) -> Unit,
    ) {
        val nsd = context.getSystemService<NsdManager>() ?: return
        val names = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String?, code: Int) {
                names.close()
            }
            override fun onStopDiscoveryFailed(type: String?, code: Int) = Unit
            override fun onDiscoveryStarted(type: String?) = Unit
            override fun onDiscoveryStopped(type: String?) = Unit
            override fun onServiceLost(info: NsdServiceInfo?) = Unit
            override fun onServiceFound(info: NsdServiceInfo) {
                names.trySend(info)
            }
        }
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        try {
            for (info in names) {
                val id = info.serviceName.substringAfter("$tag-", "").take(8)
                if (id !in missing) continue
                // one after the other: older Android versions refuse a second question
                val (address, port) = resolve(nsd, info) ?: continue
                onFound(address, port)
                missing -= id
                if (missing.isEmpty()) break
            }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(nsd: NsdManager, info: NsdServiceInfo): Pair<String, Int>? {
        val result = CompletableDeferred<Pair<String, Int>?>()
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo?, code: Int) {
                    result.complete(null)
                }
                override fun onServiceResolved(info: NsdServiceInfo) {
                    result.complete(info.host?.hostAddress?.let { it to info.port })
                }
            },
        )
        return withTimeoutOrNull(3.seconds) { result.await() }
    }

    class Result(val names: List<String>, val failed: List<String>, val library: Backup)

    /**
     * Puts the library of this device and those of [peers] together and gives it to all of them.
     *
     * @return null if no device gave its library
     */
    internal suspend fun sync(
        context: Context,
        peers: List<Peer>,
        own: Backup,
        merge: (Backup, Backup, Boolean) -> Backup,
    ): Result? {
        val key = key() ?: return null
        val known = devices.get().associateBy { it.id }
        val failed = mutableListOf<Peer>()
        var all = own
        val given = peers.filter { peer ->
            try {
                val answer = ask(context, key, peer.address, peer.port, Mod69LanMessage.Kind.PULL)
                if (answer.kind != Mod69LanMessage.Kind.OK) throw IOException("${answer.kind}")
                all = merge(all, unpack(answer.body), (known[peer.device.id]?.synced ?: 0L) == 0L)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                xLogE("69 LAN: no library from the other device", e)
                failed += peer
                false
            }
        }
        if (given.isEmpty()) return null

        val packed = pack(all)
        val done = given.filter { peer ->
            try {
                val answer = ask(context, key, peer.address, peer.port, Mod69LanMessage.Kind.PUSH, packed)
                (answer.kind == Mod69LanMessage.Kind.OK).also { if (!it) failed += peer }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                xLogE("69 LAN: the other device didn't take the library", e)
                failed += peer
                false
            }
        }
        markSynced(done.map { it.device.id })
        return Result(done.map { it.device.name }, failed.map { it.device.name }, all)
    }

    // endregion

    // region Pairing

    /** Makes the key of a new group if there is none. The device starts to listen then, see [port]. */
    fun prepare() {
        if (key() == null) keyText.set(Base64.getEncoder().encodeToString(Mod69LanWire.randomBytes(Mod69LanCode.KEY_BYTES)))
    }

    /** The text of the QR code, null while this device can't be reached. */
    fun code(port: Int): String? {
        val key = key() ?: return null
        val addresses = ownAddresses().ifEmpty { return null }
        return if (port == 0) null else Mod69LanCode(key, port, addresses.take(3)).toString()
    }

    fun isCode(text: String) = Mod69LanCode.read(text) != null

    /** Joins the group of the device that shows [text]. Returns that device, or null if it can't be reached. */
    suspend fun join(context: Context, text: String): Mod69LanDevice? {
        val code = Mod69LanCode.read(text) ?: return null
        val answer = code.addresses.firstNotNullOfOrNull { address ->
            try {
                ask(context, code.key, address, code.port, Mod69LanMessage.Kind.HELLO) to address
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                xLogE("69 LAN: pairing", e)
                null
            }
        } ?: return null
        val isSameGroup = key()?.contentEquals(code.key) == true
        if (!isSameGroup) devices.set(emptyList())
        keyText.set(Base64.getEncoder().encodeToString(code.key))
        learn(context, answer.first.head, answer.second)
        return answer.first.head.me
    }

    /** This device leaves its group: without the key it can't be reached any more. */
    fun leave() {
        keyText.delete()
        devices.delete()
        alwaysReachable.set(false)
    }

    // endregion

    private fun me(context: Context) = Mod69LanDevice(
        id = syncPreferences.uniqueDeviceID(),
        name = runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL,
        addresses = ownAddresses(),
        port = port.value,
    )

    private fun head(context: Context) = Mod69LanMessage.Head(me(context), devices.get().map { it.copy(synced = 0) })

    /** Remembers the device that spoke and the ones it knows, so one scan is enough for the whole group. */
    @Synchronized
    private fun learn(context: Context, head: Mod69LanMessage.Head, address: String?) {
        val ownId = me(context).id
        val known = devices.get().associateByTo(linkedMapOf()) { it.id }
        if (head.me.id != ownId) {
            val old = known[head.me.id]
            known[head.me.id] = head.me.copy(
                addresses = (listOfNotNull(address?.takeIf { it != "127.0.0.1" }) + head.me.addresses).distinct().take(4),
                port = head.me.port.takeIf { it > 0 } ?: old?.port ?: 0,
                synced = old?.synced ?: 0,
            )
        }
        head.others.filter { it.id != ownId && it.id !in known }.forEach { known[it.id] = it.copy(synced = 0) }
        if (known.isNotEmpty() && devices.get().isEmpty()) {
            // The first device of the group, on both sides of the pairing
            syncPreferences.setSyncTriggerOptions(
                syncPreferences.getSyncTriggerOptions().copy(syncOnAppStart = true, syncOnAppResume = true),
            )
        }
        if (known.values.toList() != devices.get()) devices.set(known.values.toList())
    }

    @Synchronized
    private fun markSynced(ids: List<String>) {
        val now = System.currentTimeMillis()
        devices.set(devices.get().map { if (it.id in ids) it.copy(synced = now) else it })
    }

    /** The addresses of this device at home: Wi-Fi, cable or its own hotspot, not the mobile network or a VPN. */
    fun ownAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { net -> net.isUp && !net.isLoopback && NOT_HOME.none { net.name.startsWith(it) } }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is Inet4Address && it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }
    }.getOrDefault(emptyList())

    private val NOT_HOME = listOf("tun", "ppp", "rmnet", "ccmni", "wwan", "dummy", "ipsec", "clat")

    private fun pack(library: Backup): ByteArray = ByteArrayOutputStream().also { bytes ->
        GZIPOutputStream(bytes).use { it.write(protoBuf.encodeToByteArray(Backup.serializer(), library)) }
    }.toByteArray()

    private fun unpack(bytes: ByteArray): Backup =
        protoBuf.decodeFromByteArray(Backup.serializer(), GZIPInputStream(bytes.inputStream()).use { it.readBytes() })
}
// KMK <--
