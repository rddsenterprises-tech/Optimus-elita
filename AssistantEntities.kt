package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val isFromUser: Boolean,
    val personaName: String,
    val text: String,
    val imageUri: String? = null,
    val actionSummary: String? = null,
    val webSourcesSerialized: String? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_notes")
data class MemoryNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val createdByPersona: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "phone_action_logs")
data class PhoneActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val personaName: String,
    val actionTitle: String,
    val resultSummary: String,
    val succeeded: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)
