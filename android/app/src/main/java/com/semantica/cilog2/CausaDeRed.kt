package com.semantica.cilog2

import java.io.IOException
import java.net.SocketTimeoutException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * React Native solo le pasa a JS el mensaje del fallo de red ("Failed to connect to
 * host/ip:443"). El motivo real (ENETUNREACH, ECONNREFUSED...) y las demás direcciones que
 * OkHttp intentó quedan en la causa y en las excepciones suprimidas: aquí se agregan al
 * mensaje para que lleguen al reporte de errores. El usuario nunca ve este texto.
 */
class CausaDeRed : Interceptor {

  override fun intercept(chain: Interceptor.Chain): Response =
    try {
      chain.proceed(chain.request())
    } catch (e: IOException) {
      val detalle = detalleDe(e)
      // React Native reconoce el tiempo agotado por la clase exacta: esa no se envuelve.
      if (detalle.isEmpty() || e.javaClass == SocketTimeoutException::class.java) throw e
      throw IOException("${e.message} | $detalle", e)
    }

  internal fun detalleDe(e: Throwable): String {
    val partes = mutableListOf<String>()
    var causa = e.cause
    while (causa != null && partes.size < MAX_CAUSAS) {
      partes += describir(causa)
      causa = causa.cause
    }
    // Las otras direcciones del servidor que también fallaron.
    e.suppressed.take(MAX_SUPRIMIDAS).forEach { otra ->
      partes += "+ ${describir(otra)}" + (otra.cause?.let { " (${limpiar(it.message)})" } ?: "")
    }
    return partes.joinToString(" | ")
  }

  private fun describir(t: Throwable) = "${t.javaClass.simpleName}: ${limpiar(t.message)}"

  /** Quita la dirección IP del propio teléfono: no hace falta y es un dato del usuario. */
  private fun limpiar(mensaje: String?) = (mensaje ?: "").replace(DIRECCION_LOCAL, "")

  private companion object {
    const val MAX_CAUSAS = 3
    const val MAX_SUPRIMIDAS = 3
    val DIRECCION_LOCAL = Regex(""" from /\S+ \(port \d+\)""")
  }
}
