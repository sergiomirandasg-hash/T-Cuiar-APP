package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class AthleteProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val whatsappPhone: String = "",
    val category: String = "Masculino", // "Masculino" or "Feminino"
    val position: String = "Ambos",     // "Direita", "Esquerda", "Ambos"
    val level: String = "Intermédio",   // "Iniciante", "Intermédio", "Avançado"
    val email: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Player(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "Masculino", // "Masculino" or "Feminino"
    val whatsappPhone: String? = null,
    val fixedPartnerId: String? = null,
    val fixedPartnerName: String? = null,
    val inscribedAtMs: Long = 0L,
    val confirmedNotified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Winner(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val title: String = "",
    val date: String = "",
    val player1: String = "",
    val player2: String = "",
    val score: String = "",
    val imageUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BotChatMessage(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val sender: String = "bot", // "user" or "bot"
    val text: String = "",
    val actionSummary: String? = null,
    val whatsappBroadcastText: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
