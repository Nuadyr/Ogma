package io.github.nuadyr.ogma
import android.content.SharedPreferences
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** Sends a job as an IPP Print-Job over TLS. The printer refuses unencrypted IPP. */
object Net {
    private const val PORT = 631
    private const val BUSY = 0x0507
    private const val TRIES = 12
    private const val WAIT_MS = 5_000L

    /** Where the printer's certificate is remembered. */
    fun pinKey(ip: String) = "cert:$ip"

    fun send(
        ip: String,
        data: File,
        prefs: SharedPreferences,
    ) {
        val header = request(ip)
        var status = BUSY
        var tries = 0
        while (status == BUSY && tries < TRIES) {
            if (tries++ > 0) Thread.sleep(WAIT_MS)
            status = post(ip, header, data, prefs)
        }
        if (status == BUSY) throw IOException("The printer is busy. Turn it off and on, then try again.")
        if (status > 0xFF) throw IOException("The printer rejected the job (IPP status %04x)".format(status))
    }

    private fun request(ip: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        val out = DataOutputStream(bytes)

        fun attribute(
            tag: Int,
            name: String,
            value: String,
        ) {
            out.writeByte(tag)
            out.writeShort(name.length)
            out.writeBytes(name)
            out.writeShort(value.length)
            out.writeBytes(value)
        }
        out.writeShort(0x0101) // IPP 1.1
        out.writeShort(0x0002) // Print-Job
        out.writeInt(1) // request id
        out.writeByte(0x01) // operation attributes follow
        attribute(0x47, "attributes-charset", "utf-8")
        attribute(0x48, "attributes-natural-language", "en")
        attribute(0x45, "printer-uri", "ipps://$ip:$PORT/ipp/print")
        attribute(0x42, "requesting-user-name", "ogma")
        attribute(0x42, "job-name", "Ogma")
        attribute(0x49, "document-format", "application/vnd.epson.escpr")
        out.writeByte(0x03) // end of attributes
        return bytes.toByteArray()
    }

    /** Returns the IPP status code. */
    private fun post(
        ip: String,
        header: ByteArray,
        data: File,
        prefs: SharedPreferences,
    ): Int {
        val tls = SSLContext.getInstance("TLS")
        tls.init(null, arrayOf(PinnedTrust(pinKey(ip), prefs)), null)
        val connection = URL("https://$ip:$PORT/ipp/print").openConnection() as HttpsURLConnection
        try {
            connection.sslSocketFactory = tls.socketFactory
            // The certificate names the printer, not its address. The pin identifies it instead.
            connection.hostnameVerifier = HostnameVerifier { _, _ -> true }
            connection.connectTimeout = 8_000
            connection.readTimeout = 120_000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/ipp")
            connection.setFixedLengthStreamingMode(header.size + data.length())
            connection.outputStream.use { out ->
                out.write(header)
                data.inputStream().use { it.copyTo(out) }
            }
            val http = connection.responseCode
            if (http != 200) throw IOException("The printer answered HTTP $http")
            val reply = connection.inputStream.use { it.readNBytes(4) }
            if (reply.size < 4) throw IOException("The printer sent no reply")
            return ((reply[2].toInt() and 0xFF) shl 8) or (reply[3].toInt() and 0xFF)
        } finally {
            connection.disconnect()
        }
    }

    /** The printer signs its own certificate, so trust the first one seen and only that one afterwards. */
    private class PinnedTrust(
        private val key: String,
        private val prefs: SharedPreferences,
    ) : X509TrustManager {
        override fun checkServerTrusted(
            chain: Array<X509Certificate>,
            authType: String,
        ) {
            val digest = MessageDigest.getInstance("SHA-256").digest(chain[0].encoded)
            val seen = digest.joinToString("") { "%02x".format(it) }
            val known = prefs.getString(key, null)
            if (known == null) {
                prefs.edit().putString(key, seen).apply()
            } else if (known != seen) {
                throw CertificateException("The printer's certificate changed. Tap Save address to trust it again.")
            }
        }

        override fun checkClientTrusted(
            chain: Array<X509Certificate>,
            authType: String,
        ): Unit = throw CertificateException("Not used")

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}
