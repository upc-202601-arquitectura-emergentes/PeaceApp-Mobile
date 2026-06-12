package com.innovatech.peaceapp

object HttpUri {
    // Celular físico por USB: requiere `adb reverse tcp:8080 tcp:8080` (el 8080 del fono se redirige al Gateway de la Mac).
    const val url: String = "http://127.0.0.1:8080/"
    // Emulador Android (llega a la Mac):  "http://10.0.2.2:8080/"
    // Producción (caída):                 "https://peaceapp.duckdns.org/"
    // Celular físico en la misma WiFi:    "http://<IP-de-tu-Mac>:8080/"
}