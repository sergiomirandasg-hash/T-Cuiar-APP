package com.example.ai

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.example.data.Player
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Calendar

private const val TAG = "PadelWhatsAppBot"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ParsedBotPlayer(
    val name: String,
    val category: String,
    val phone: String?
)

data class BotDecision(
    val reply: String,
    val actionType: String,
    val playersToAdd: List<ParsedBotPlayer>,
    val checkedPlayerName: String?,
    val whatsappBroadcastText: String?
)

class PadelWhatsAppBotEngine {

    private val botSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Friendly, clear Portuguese (Angola/Portugal) reply to the user explaining the result, confirming player status, or summarizing list changes."
            ),
            "actionType" to Schema.enumeration(
                values = listOf(
                    "NONE",
                    "ADD_PLAYERS",
                    "CHECK_STATUS",
                    "GENERATE_LIST",
                    "BROADCAST_CONFIRMATIONS"
                ),
                description = "The action the app should execute based on the user's message."
            ),
            "playersToAdd" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Full name of the player to inscribe"),
                        "category" to Schema.enumeration(
                            values = listOf("Masculino", "Feminino"),
                            description = "Player category; infer Feminino for female names or (F)/♀ markers, otherwise Masculino"
                        ),
                        "phone" to Schema.string(
                            description = "Optional WhatsApp phone number if provided in message",
                            nullable = true
                        )
                    ),
                    optionalProperties = listOf("phone")
                ),
                description = "Players extracted from the message when actionType is ADD_PLAYERS. Empty if none.",
                nullable = true
            ),
            "checkedPlayerName" to Schema.string(
                description = "Player name whose Saturday confirmation status was queried when actionType is CHECK_STATUS.",
                nullable = true
            ),
            "whatsappBroadcastText" to Schema.string(
                description = "Ready-to-send WhatsApp message formatted with emojis, numbered confirmed list (1-32), reserves (R1+), or confirmation announcement.",
                nullable = true
            )
        ),
        optionalProperties = listOf("playersToAdd", "checkedPlayerName", "whatsappBroadcastText")
    )

    private val systemPrompt = """
        Tu és o Bot Oficial WhatsApp do grupo 'Tá Cuiar Padel Team' (Missa de Sábado).
        Regras do Clube que deves conhecer sempre:
        - Os jogos da Missa decorrem todos os Sábados às 10:30 (concentração obrigatória às 10:15).
        - A lista principal tem no máximo 32 jogadores confirmados (8 campos: Campos 1-4 Masculino, Campos 5-8 Misto).
        - Do 33º inscrito em diante ficam na Fila de Suplentes / Reservas (R1, R2, ...).
        - As inscrições abrem oficialmente às Quintas-feiras às 15:00.
        - Atrasos: todo participante que esteja atrasado será substituído(a) pelo(a) suplente que se encontrar no clube; caso encontre o(a) suplente já em campo, perde automaticamente o lugar.
        - Cancelamentos até 24h antes têm multa de 4.000 Kz; após lançamento da lista / antes do jogo têm multa de 14.500 Kz; desistência depois da 00h00 sujeita ao pagamento completo de um campo (multa de 28.000 Kz).

        As tuas funções principais:
        1. CRIAR / ATUALIZAR A LISTA DE INSCRIÇÕES: Se o utilizador enviar nomes (ex: "Inscreve o João Silva e a Ana Costa (F) 923111222", ou colar uma lista do WhatsApp com números/nomes), usa actionType = "ADD_PLAYERS" e preenche playersToAdd com todos os nomes novos que ainda NÃO estão na lista atual (evita duplicados!). Inclui também em whatsappBroadcastText a lista atualizada pronta a enviar para o WhatsApp se fizer sentido.
        2. VERIFICAR CONFIRMAÇÃO PARA SÁBADO: Se perguntarem se um jogador está confirmado ("O Ivan joga sábado?", "Estou confirmado?", "Qual é a minha vaga?"), usa actionType = "CHECK_STATUS", verifica exatamente na lista atual fornecida no contexto:
           - Posições 1 a 32 = CONFIRMADO para os jogos de Sábado (+ indica o nº da vaga, dupla fixa se tiver, campo se já sorteado, concentração às 10:15).
           - Posição >= 33 = RESERVA (R1, R2, etc.) na fila de espera.
           - Não encontrado = Não inscrito ainda.
           Preenche também whatsappBroadcastText com uma mensagem personalizada pronta para enviar ao jogador via WhatsApp!
        3. GERAR MENSAGEM / LISTA WHATSAPP: Se pedirem para gerar a lista do WhatsApp ou aviso de confirmação para o grupo, usa actionType = "GENERATE_LIST" ou "BROADCAST_CONFIRMATIONS" e cria um texto limpo e apelativo em whatsappBroadcastText pronto para partilhar no WhatsApp.

        Responde sempre em Português claro, cordial e desportivo.
    """.trimIndent()

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = botSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemPrompt) }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun processMessage(
        userMessage: String,
        currentUserDisplayName: String?,
        saturdayDate: String,
        isInscriptionsOpen: Boolean,
        players: List<Player>,
        courtLookup: Map<String, Int>
    ): BotDecision {
        val confirmedListText = if (players.isEmpty()) {
            "(Lista vazia)"
        } else {
            players.mapIndexed { idx, p ->
                val slot = if (idx < 32) "#${idx + 1} CONFIRMADO" else "R${idx - 31} RESERVA"
                val courtInfo = courtLookup[p.docId]?.let { " | Campo $it" } ?: ""
                val partnerInfo = p.fixedPartnerName?.let { " | Dupla Fixa: $it" } ?: ""
                val phoneInfo = p.whatsappPhone?.let { " | WA: $it" } ?: ""
                "$slot: ${p.name} (${p.category}$courtInfo$partnerInfo$phoneInfo)"
            }.joinToString("\n")
        }

        val prompt = """
            CONTEXTO ATUAL DO CLUBE:
            - Próximo Sábado: $saturdayDate (Concentração 10:15, Início 10:30)
            - Estado das inscrições: ${if (isInscriptionsOpen) "ABERTAS" else "FECHADAS"}
            - Utilizador autenticado: ${currentUserDisplayName ?: "Atleta"}
            - Total inscritos: ${players.size} (Confirmados: ${players.take(32).size}/32, Reservas: ${(players.size - 32).coerceAtLeast(0)})

            LISTA ATUAL POR ORDEM DE INSCRIÇÃO:
            $confirmedListText

            MENSAGEM DO UTILIZADOR:
            $userMessage
        """.trimIndent()

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("O assistente devolveu uma resposta vazia.")
        }

        val json = JSONObject(jsonString)
        val reply = json.optString("reply", "Pedido processado.")
        val actionType = json.optString("actionType", "NONE")
        val checkedName = json.optString("checkedPlayerName").takeIf { it.isNotBlank() && it != "null" }
        val broadcastText = json.optString("whatsappBroadcastText").takeIf { it.isNotBlank() && it != "null" }

        val playersArray = json.optJSONArray("playersToAdd")
        val parsedPlayers = buildList {
            if (playersArray != null) {
                for (i in 0 until playersArray.length()) {
                    val item = playersArray.optJSONObject(i) ?: continue
                    val name = item.optString("name").trim()
                    if (name.isNotEmpty()) {
                        val rawCategory = item.optString("category", "Masculino")
                        val category = if (rawCategory == "Feminino") "Feminino" else "Masculino"
                        val phone = item.optString("phone").takeIf { it.isNotBlank() && it != "null" }
                        add(ParsedBotPlayer(name = name, category = category, phone = phone))
                    }
                }
            }
        }

        return BotDecision(
            reply = reply,
            actionType = actionType,
            playersToAdd = parsedPlayers,
            checkedPlayerName = checkedName,
            whatsappBroadcastText = broadcastText
        )
    }
}

object WhatsAppLauncher {

    fun normalizePhoneForWhatsApp(rawPhone: String?): String? {
        val digits = rawPhone.orEmpty().filter { it.isDigit() }
        if (digits.length < 7) return null
        return when {
            digits.startsWith("244") && digits.length >= 12 -> digits
            digits.length == 9 && digits.startsWith("9") -> "244$digits"
            else -> digits
        }
    }

    fun sendDirectWhatsAppMessage(
        context: Context,
        phone: String?,
        message: String
    ) {
        val normalized = normalizePhoneForWhatsApp(phone)
        if (normalized != null) {
            try {
                val encoded = URLEncoder.encode(message, "UTF-8")
                val uri = Uri.parse("https://wa.me/$normalized?text=$encoded")
                val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Fall back to WhatsApp share intent below
            }
        }
        shareListToWhatsApp(context, message)
    }

    fun shareListToWhatsApp(context: Context, message: String) {
        val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in packages) {
            try {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return
                }
            } catch (_: Exception) {
                // Try next package or fallback chooser
            }
        }

        val fallback = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(fallback, "Enviar via WhatsApp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Nenhuma app disponível para partilhar.", Toast.LENGTH_SHORT).show()
        }
    }

    fun buildPlayerStatusMessage(
        player: Player,
        indexInList: Int,
        assignedCourtNumber: Int?,
        partnerName: String?,
        saturdayDate: String
    ): String {
        val isConfirmed = indexInList in 0 until 32
        return if (isConfirmed) {
            val courtPart = assignedCourtNumber?.let { "\n🏟️ Campo atribuído: *Campo $it*" } ?: ""
            val partnerPart = partnerName?.let { "\n🤝 Dupla fixa: *$it*" } ?: ""
            """
            🎾 *TÁ CUIAR PADEL TEAM — MISSA DE SÁBADO*
            Olá *${player.name}*!
            ✅ A tua inscrição está *CONFIRMADA* na vaga *#${indexInList + 1}/32* para *$saturdayDate*.$courtPart$partnerPart
            ⏰ Concentração: *10:15* | Início dos jogos: *10:30*.
            Boa Missa! 🏆
            """.trimIndent()
        } else {
            val reserveNum = (indexInList - 31).coerceAtLeast(1)
            """
            🎾 *TÁ CUIAR PADEL TEAM — MISSA DE SÁBADO*
            Olá *${player.name}*!
            ⏳ Estás na lista de *SUPLENTES / RESERVA (R$reserveNum)* para *$saturdayDate*.
            Assim que abrir uma vaga nos 32 confirmados, avisamos-te por aqui!
            """.trimIndent()
        }
    }

    fun buildFullInscriptionsWhatsAppList(
        players: List<Player>,
        saturdayDate: String
    ): String {
        val confirmed = players.take(32)
        val reserves = if (players.size > 32) players.drop(32) else emptyList()

        val sb = StringBuilder()
        sb.appendLine("🎾 *TÁ CUIAR PADEL TEAM — MISSA DE SÁBADO*")
        sb.appendLine("📅 *$saturdayDate*")
        sb.appendLine("⏰ Concentração: 10:15 | Jogos: 10:30")
        sb.appendLine()
        sb.appendLine("✅ *CONFIRMADOS (${confirmed.size}/32):*")
        if (confirmed.isEmpty()) {
            sb.appendLine("_Ainda sem inscritos._")
        } else {
            confirmed.forEachIndexed { idx, p ->
                val cat = if (p.category == "Feminino") "♀" else "♂"
                val pair = p.fixedPartnerName?.let { " (c/ $it)" } ?: ""
                sb.appendLine("${idx + 1}. ${p.name} $cat$pair")
            }
        }
        if (reserves.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("⏳ *SUPLENTES / RESERVAS (${reserves.size}):*")
            reserves.forEachIndexed { idx, p ->
                val cat = if (p.category == "Feminino") "♀" else "♂"
                sb.appendLine("R${idx + 1}. ${p.name} $cat")
            }
        }
        return sb.toString().trim()
    }

    fun computeSaturdayDateString(): String {
        val cal = Calendar.getInstance()
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val daysToSaturday = (Calendar.SATURDAY - dayOfWeek + 7) % 7
        val correctedDays = if (
            daysToSaturday == 0 &&
            (cal.get(Calendar.HOUR_OF_DAY) > 10 || (cal.get(Calendar.HOUR_OF_DAY) == 10 && cal.get(Calendar.MINUTE) >= 30))
        ) 7 else daysToSaturday
        cal.add(Calendar.DAY_OF_MONTH, correctedDays)
        val monthNames = arrayOf(
            "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
        )
        return "Sábado, ${cal.get(Calendar.DAY_OF_MONTH)} de ${monthNames[cal.get(Calendar.MONTH)]}"
    }
}
