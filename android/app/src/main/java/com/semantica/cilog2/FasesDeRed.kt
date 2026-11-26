package com.semantica.cilog2

import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import okhttp3.Call
import okhttp3.Connection
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Protocol

/**
 * Cuando una petición se corta por tiempo, React Native solo dice "timeout". Aquí se anota en
 * qué fase iba (resolver el nombre, conectar a qué dirección, cifrado, esperando respuesta) y
 * cuánto llevaba, y al fallar se deja como rastro en Sentry: sale en el reporte del fallo.
 * Una instancia por petición. No guarda rutas, cuerpos ni la dirección del teléfono.
 */
class FasesDeRed : EventListener() {
  private val inicio = System.nanoTime()
  private val recorrido = StringBuilder()
  private var fase = "en cola"
  private var desde = inicio
  private var direcciones = 0
  private var masLenta = ""
  private var msMasLenta = -1L

  private fun ms(desdeNanos: Long) = (System.nanoTime() - desdeNanos) / 1_000_000

  @Synchronized
  private fun pasar(nueva: String) {
    val duracion = ms(desde)
    if (duracion > msMasLenta) {
      masLenta = fase
      msMasLenta = duracion
    }
    if (recorrido.length < MAX_RECORRIDO) recorrido.append("$fase ${duracion}ms > ")
    fase = nueva
    desde = System.nanoTime()
  }

  override fun dnsStart(call: Call, domainName: String) = pasar("dns")

  override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
    direcciones = inetAddressList.size
    pasar("dns listo (${inetAddressList.count { it is Inet6Address }} ipv6 de $direcciones)")
  }

  override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) =
    pasar("conectar ${inetSocketAddress.address?.hostAddress ?: inetSocketAddress.hostString}")

  override fun secureConnectStart(call: Call) = pasar("cifrado")

  override fun secureConnectEnd(call: Call, handshake: Handshake?) = pasar("cifrado listo")

  override fun connectFailed(
    call: Call,
    inetSocketAddress: InetSocketAddress,
    proxy: Proxy,
    protocol: Protocol?,
    ioe: IOException,
  ) = pasar("conexión fallida (${ioe.javaClass.simpleName})")

  override fun connectionAcquired(call: Call, connection: Connection) = pasar("conectado")

  override fun requestHeadersStart(call: Call) = pasar("enviar")

  override fun requestBodyEnd(call: Call, byteCount: Long) = pasar("esperar respuesta")

  override fun requestHeadersEnd(call: Call, request: okhttp3.Request) = pasar("esperar respuesta")

  override fun responseHeadersStart(call: Call) = pasar("leer respuesta")

  @Synchronized
  override fun callFailed(call: Call, ioe: IOException) {
    val rastro =
      Breadcrumb().apply {
        category = "red"
        level = SentryLevel.WARNING
        // Al cortarse, la última fase suele durar 0 ms: lo que importa es dónde se fue el tiempo.
        if (ms(desde) > msMasLenta) {
          masLenta = fase
          msMasLenta = ms(desde)
        }
        message = "Falló la petición; lo más lento: $masLenta (${msMasLenta} ms)"
        setData("fase_lenta", masLenta)
        setData("ms_fase_lenta", msMasLenta)
        setData("ultima_fase", fase)
        setData("ms_total", ms(inicio))
        setData("recorrido", recorrido.toString() + fase)
        setData("error", ioe.javaClass.simpleName)
        call.request().header("X-Request-ID")?.let { setData("request_id", it) }
      }
    Sentry.addBreadcrumb(rastro)
  }

  private companion object {
    const val MAX_RECORRIDO = 400
  }
}
