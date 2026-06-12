package com.innovatech.peaceapp.Chat

import android.os.Bundle
import android.util.Log
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.innovatech.peaceapp.Chat.Beans.ChatMessage
import com.innovatech.peaceapp.Chat.Beans.ChatRequest
import com.innovatech.peaceapp.Chat.Beans.ChatResponse
import com.innovatech.peaceapp.Chat.Models.RetrofitClientChat
import com.innovatech.peaceapp.R
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class ChatActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var input: EditText
    private lateinit var adapter: ChatAdapter
    private val messages = mutableListOf<ChatMessage>()

    private var lat: Double? = null
    private var lng: Double? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        // Ubicación opcional (si MapActivity la envía) para dar contexto al chat
        if (intent.hasExtra("lat")) lat = intent.getDoubleExtra("lat", 0.0)
        if (intent.hasExtra("lng")) lng = intent.getDoubleExtra("lng", 0.0)

        recycler = findViewById(R.id.chatRecycler)
        input = findViewById(R.id.chatInput)
        val btnSend = findViewById<TextView>(R.id.btnSend)
        val btnBack = findViewById<TextView>(R.id.btnBack)

        adapter = ChatAdapter(messages)
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        // Mensaje de bienvenida del asistente
        addBot("¡Hola! Soy el asistente de seguridad de PeaceApp. Pregúntame por una zona, por ejemplo: \"¿Es seguro Gamarra?\" o \"¿Cuáles son las zonas más peligrosas?\".")

        btnBack.setOnClickListener { finish() }
        btnSend.setOnClickListener { send() }
    }

    private fun send() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        addUser(text)
        input.text.clear()

        val thinkingIndex = adapter.add(ChatMessage("Escribiendo…", false))
        scrollToEnd()

        val req = ChatRequest(text, lat, lng)
        RetrofitClientChat.api.chat(req).enqueue(object : Callback<ChatResponse> {
            override fun onResponse(call: Call<ChatResponse>, response: Response<ChatResponse>) {
                val body = response.body()
                val answer = if (response.isSuccessful && body?.answer != null)
                    body.answer
                else
                    "No pude obtener respuesta del asistente. Intenta de nuevo."
                adapter.update(thinkingIndex, ChatMessage(answer, false))
                scrollToEnd()
            }

            override fun onFailure(call: Call<ChatResponse>, t: Throwable) {
                Log.e("ChatAI", "Error: ${t.message}")
                adapter.update(thinkingIndex, ChatMessage("Error de conexión con el asistente.", false))
                scrollToEnd()
            }
        })
    }

    private fun addUser(text: String) { adapter.add(ChatMessage(text, true)); scrollToEnd() }
    private fun addBot(text: String) { adapter.add(ChatMessage(text, false)); scrollToEnd() }
    private fun scrollToEnd() { recycler.post { recycler.scrollToPosition(adapter.itemCount - 1) } }
}
