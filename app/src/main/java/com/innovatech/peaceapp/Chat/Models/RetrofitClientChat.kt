package com.innovatech.peaceapp.Chat.Models

import com.innovatech.peaceapp.Chat.Interface.PlaceHolderChat
import com.innovatech.peaceapp.HttpUri
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClientChat {
    // Gemini puede tardar varios segundos: timeouts holgados.
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val api: PlaceHolderChat = Retrofit.Builder()
        .baseUrl(HttpUri.url)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(PlaceHolderChat::class.java)
}
