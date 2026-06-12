package com.innovatech.peaceapp.Chat.Interface

import com.innovatech.peaceapp.Chat.Beans.ChatRequest
import com.innovatech.peaceapp.Chat.Beans.ChatResponse
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.POST

interface PlaceHolderChat {
    @POST("api/v1/ai/chat")
    fun chat(@Body request: ChatRequest): Call<ChatResponse>
}
