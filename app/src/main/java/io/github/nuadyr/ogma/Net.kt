package io.github.nuadyr.ogma
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

object Net {
    private fun open(
        ip: String,
        port: Int,
    ) = Socket().apply {
        soTimeout = 60_000
        connect(InetSocketAddress(ip, port), 8_000)
    }

    fun send(
        ip: String,
        data: File,
    ) {
        val raw =
            try {
                open(ip, 9100)
            } catch (e: IOException) {
                null
            }
        if (raw != null) {
            raw.use { s -> data.inputStream().use { it.copyTo(s.getOutputStream()) } }
        } else {
            lpr(ip, data)
        }
    }

    private fun lpr(
        ip: String,
        data: File,
    ) = open(ip, 515).use { s ->
        val out = s.getOutputStream()

        fun ack() {
            if (s.getInputStream().read() != 0) throw IOException("Printer refused the LPR job")
        }

        fun line(t: String) {
            out.write(t.toByteArray())
            out.flush()
            ack()
        }
        line("\u0002PASSTHRU\n")
        val control = "Handroid\nPprint\nldfA001android\n".toByteArray()
        line("\u0002${control.size} cfA001android\n")
        out.write(control)
        out.write(0)
        out.flush()
        ack()
        line("\u0003${data.length()} dfA001android\n")
        data.inputStream().use { it.copyTo(out) }
        out.write(0)
        out.flush()
        ack()
    }
}
