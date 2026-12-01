package com.innovatech.peaceapp

/** Las evidencias se guardan como ruta relativa del backend; aquí se resuelven contra la URL del Gateway. */
object ImageUrl {
    fun resolve(url: String?): String? =
        if (url != null && url.startsWith("/")) HttpUri.url.trimEnd('/') + url else url
}
