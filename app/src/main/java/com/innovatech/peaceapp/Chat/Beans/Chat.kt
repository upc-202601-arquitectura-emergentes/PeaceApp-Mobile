package com.innovatech.peaceapp.Chat.Beans

// Contrato con AIService (POST api/v1/ai/chat)
data class ChatRequest(
    val message: String,
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class ChatResponse(
    val answer: String?,
    val zonesConsidered: Int,
    val provider: String?
)

// Modelo de UI para cada burbuja del chat
data class ChatMessage(
    val text: String,
    val isUser: Boolean
)
