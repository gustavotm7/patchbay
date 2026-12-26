package dev.patchbay.simulators

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.concurrent.thread

/** Says every moment that [lights] are there, each from its own address, as Tuya devices broadcast it. Loopback only; listen on [port]. */
public class TuyaAnnouncer(private val lights: List<TuyaSimulator>) : AutoCloseable {
    public val port: Int = DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), 0)).use { it.localPort }
    @Volatile private var closed = false

    init {
        for (l in lights) thread(isDaemon = true, name = "tuya-sim-announce") {
            DatagramSocket(InetSocketAddress(InetAddress.getByName(l.address), 0)).use { s ->
                val b = """{"ip":"${l.address}","gwId":"${l.deviceId}","version":"${l.version}"}""".toByteArray()
                while (!closed) { runCatching { s.send(DatagramPacket(b, b.size, InetAddress.getLoopbackAddress(), port)) }; Thread.sleep(150) }
            }
        }
    }

    override fun close() { closed = true }
}
