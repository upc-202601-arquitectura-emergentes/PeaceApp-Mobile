package com.innovatech.peaceapp.Sos

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * HU-09: envía el aviso SOS por SMS a los contactos de confianza.
 * Regla de calidad: nunca falla en silencio; siempre llama a [enviar] -> alTerminar.
 */
class SosSender(context: Context) {

    private val context = context.applicationContext

    fun enviar(telefonos: List<String>, mensaje: String, alTerminar: (enviados: Int, total: Int) -> Unit) {
        val numeros = telefonos.map { it.replace("[^\\d+]".toRegex(), "") }.filter { it.isNotEmpty() }.distinct()
        if (numeros.isEmpty()) {
            alTerminar(0, 0)
            return
        }

        val accion = "${context.packageName}.SOS_ENVIADO.${System.nanoTime()}"
        val handler = Handler(Looper.getMainLooper())
        var respondidos = 0
        var enviados = 0
        var terminado = false
        var receptor: BroadcastReceiver? = null

        fun terminar() {
            if (terminado) return
            terminado = true
            handler.removeCallbacksAndMessages(null)
            receptor?.let { context.unregisterReceiver(it) }
            alTerminar(enviados, numeros.size)
        }

        val escucha = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                respondidos++
                if (resultCode == Activity.RESULT_OK) enviados++
                if (respondidos >= numeros.size) terminar()
            }
        }
        receptor = escucha
        ContextCompat.registerReceiver(context, escucha, IntentFilter(accion), ContextCompat.RECEIVER_NOT_EXPORTED)

        val sms = SmsManager.getDefault()
        numeros.forEachIndexed { i, numero ->
            val resultado = PendingIntent.getBroadcast(
                context, i, Intent(accion).setPackage(context.packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
            )
            try {
                sms.sendTextMessage(numero, null, mensaje, resultado, null)
            } catch (e: Exception) {
                Log.e("SOS", "No se pudo enviar el SMS: ${e.message}")
                respondidos++
            }
        }

        // Si el sistema no responde, se informa con lo que se haya confirmado.
        if (respondidos >= numeros.size) terminar() else handler.postDelayed({ terminar() }, ESPERA_MS)
    }

    companion object {
        private const val ESPERA_MS = 15_000L

        /** Sin tildes a propósito: así el SMS viaja en un solo mensaje de 160 caracteres. */
        fun mensaje(latitud: Double, longitud: Double): String =
            if (latitud == 0.0 && longitud == 0.0)
                "SOS PocketGuardians: necesito ayuda. No pude obtener mi ubicacion, llamame."
            else
                "SOS PocketGuardians: necesito ayuda. Mi ubicacion: https://maps.google.com/?q=" +
                    String.format(Locale.US, "%.6f,%.6f", latitud, longitud)
    }
}
