package com.innovatech.peaceapp.Chat

import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView
import com.innovatech.peaceapp.Chat.Beans.ChatMessage
import com.innovatech.peaceapp.R

class ChatAdapter(private val items: MutableList<ChatMessage>) :
    RecyclerView.Adapter<ChatAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val row: LinearLayout = view.findViewById(R.id.messageRow)
        val card: MaterialCardView = view.findViewById(R.id.messageCard)
        val text: TextView = view.findViewById(R.id.messageText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_chat_message, parent, false)
        return VH(v)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        holder.text.text = m.text
        val ctx = holder.itemView.context
        if (m.isUser) {
            holder.row.gravity = Gravity.END
            holder.card.setCardBackgroundColor(ctx.getColor(R.color.peaceapp_blue))
            holder.text.setTextColor(ctx.getColor(R.color.white))
        } else {
            holder.row.gravity = Gravity.START
            holder.card.setCardBackgroundColor(ctx.getColor(R.color.peaceapp_green_extra_light))
            holder.text.setTextColor(ctx.getColor(R.color.black))
        }
    }

    fun add(message: ChatMessage): Int {
        items.add(message)
        notifyItemInserted(items.size - 1)
        return items.size - 1
    }

    fun update(index: Int, message: ChatMessage) {
        items[index] = message
        notifyItemChanged(index)
    }
}
