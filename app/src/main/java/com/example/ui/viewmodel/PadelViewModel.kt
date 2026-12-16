package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.PadelWhatsAppBotEngine
import com.example.ai.WhatsAppLauncher
import com.example.data.AthleteProfile
import com.example.data.BotChatMessage
import com.example.data.FirestorePadelRepository
import com.example.data.Player
import com.example.data.UiState
import com.example.data.Winner
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.Calendar

private const val TAG = "PadelViewModel"

class PadelViewModel(
    private val repository: FirestorePadelRepository,
    private val botEngine: PadelWhatsAppBotEngine,
    private val currentUserId: String,
    private val userEmail: String?
) : ViewModel() {

    private val _profileState = MutableStateFlow<UiState<AthleteProfile?>>(UiState.Loading)
    val profileState: StateFlow<UiState<AthleteProfile?>> = _profileState.asStateFlow()

    private val _athleteProfile = MutableStateFlow<AthleteProfile?>(null)
    val athleteProfile: StateFlow<AthleteProfile?> = _athleteProfile.asStateFlow()

    private val _playersState = MutableStateFlow<UiState<List<Player>>>(UiState.Loading)
    val playersState: StateFlow<UiState<List<Player>>> = _playersState.asStateFlow()

    private val _allPlayers = MutableStateFlow<List<Player>>(emptyList())
    val allPlayers: StateFlow<List<Player>> = _allPlayers.asStateFlow()

    private val _winnersState = MutableStateFlow<UiState<List<Winner>>>(UiState.Loading)
    val winnersState: StateFlow<UiState<List<Winner>>> = _winnersState.asStateFlow()

    private val _allWinners = MutableStateFlow<List<Winner>>(emptyList())
    val allWinners: StateFlow<List<Winner>> = _allWinners.asStateFlow()

    private val _botMessagesState = MutableStateFlow<UiState<List<BotChatMessage>>>(UiState.Loading)
    val botMessagesState: StateFlow<UiState<List<BotChatMessage>>> = _botMessagesState.asStateFlow()

    private val _botMessages = MutableStateFlow<List<BotChatMessage>>(emptyList())
    val botMessages: StateFlow<List<BotChatMessage>> = _botMessages.asStateFlow()

    private val _isBotThinking = MutableStateFlow(false)
    val isBotThinking: StateFlow<Boolean> = _isBotThinking.asStateFlow()

    private val _botError = MutableStateFlow<String?>(null)
    val botError: StateFlow<String?> = _botError.asStateFlow()

    val isScheduleBypassed = MutableStateFlow(false)
    val isAdminMode = MutableStateFlow(true)
    val hasCompletedDraw = MutableStateFlow(false)

    val mixedPairs = MutableStateFlow<List<Pair<Player, Player>>>(emptyList())
    val mixedExtra = MutableStateFlow<Player?>(null)
    val masculinePairs = MutableStateFlow<List<Pair<Player, Player>>>(emptyList())
    val masculineExtra = MutableStateFlow<Player?>(null)
    val masculineCourtNumbers = MutableStateFlow(listOf(1, 2, 3, 4))
    val mixedCourtNumbers = MutableStateFlow(listOf(5, 6, 7, 8))
    val fixedPairIds = MutableStateFlow<Set<String>>(emptySet())

    private var defaultWinnersSeeded = false
    private val inFlightPlayerNames = mutableSetOf<String>()

    init {
        observeUserProfile()
        observeUserInscriptions()
        observeUserWinners()
        observeUserBotMessages()
    }

    private fun extractFirestoreMessage(error: Throwable, fallback: String): String {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return firestoreError?.localizedMessage ?: error.localizedMessage ?: fallback
    }

    private fun observeUserProfile() {
        viewModelScope.launch {
            repository.observeProfile(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _profileState.value = UiState.Error(extractFirestoreMessage(error, "Erro ao carregar perfil."))
                }
                .collect { profile ->
                    _athleteProfile.value = profile
                    _profileState.value = UiState.Success(profile)
                }
        }
    }

    private fun observeUserInscriptions() {
        viewModelScope.launch {
            repository.observeInscriptions(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _playersState.value = UiState.Error(extractFirestoreMessage(error, "Erro ao carregar inscrições."))
                }
                .collect { players ->
                    _allPlayers.value = players
                    _playersState.value = UiState.Success(players)
                    if (players.isEmpty()) {
                        mixedPairs.value = emptyList()
                        masculinePairs.value = emptyList()
                        mixedExtra.value = null
                        masculineExtra.value = null
                        fixedPairIds.value = emptySet()
                        hasCompletedDraw.value = false
                    } else if (mixedPairs.value.isEmpty() && masculinePairs.value.isEmpty()) {
                        generatePairings(players, markAsDrawn = false)
                    } else {
                        syncPairObjectsWithLatestPlayers(players)
                    }
                }
        }
    }

    private fun observeUserWinners() {
        viewModelScope.launch {
            repository.observeWinners(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _winnersState.value = UiState.Error(extractFirestoreMessage(error, "Erro ao carregar Hall of Fame."))
                }
                .collect { winners ->
                    _allWinners.value = winners
                    _winnersState.value = UiState.Success(winners)
                    if (winners.isEmpty() && !defaultWinnersSeeded) {
                        defaultWinnersSeeded = true
                        loadDefaultWinners()
                    }
                }
        }
    }

    private fun observeUserBotMessages() {
        viewModelScope.launch {
            repository.observeBotMessages(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _botMessagesState.value = UiState.Error(extractFirestoreMessage(error, "Erro ao carregar mensagens do Bot."))
                }
                .collect { msgs ->
                    _botMessages.value = msgs
                    _botMessagesState.value = UiState.Success(msgs)
                }
        }
    }

    private fun syncPairObjectsWithLatestPlayers(players: List<Player>) {
        val byId = players.associateBy { it.docId }
        val activeIds = players.take(32).map { it.docId }.toSet()

        // Recompute which players form valid pre-fixed pairs
        val validFixedIds = mutableSetOf<String>()
        for (p in players.take(32)) {
            val partnerId = p.fixedPartnerId ?: continue
            val partner = byId[partnerId] ?: continue
            if (partner.docId in activeIds && partner.fixedPartnerId == p.docId) {
                validFixedIds.add(p.docId)
                validFixedIds.add(partner.docId)
            }
        }
        fixedPairIds.value = validFixedIds

        // If any player in current pairing was deleted, regenerate
        val existingIds = (mixedPairs.value.flatMap { listOf(it.first.docId, it.second.docId) } +
            masculinePairs.value.flatMap { listOf(it.first.docId, it.second.docId) } +
            listOfNotNull(mixedExtra.value?.docId, masculineExtra.value?.docId)).toSet()

        if (existingIds != activeIds) {
            generatePairings(players, markAsDrawn = hasCompletedDraw.value)
        } else {
            mixedPairs.value = mixedPairs.value.mapNotNull { pair ->
                val a = byId[pair.first.docId]
                val b = byId[pair.second.docId]
                if (a != null && b != null) Pair(a, b) else null
            }
            masculinePairs.value = masculinePairs.value.mapNotNull { pair ->
                val a = byId[pair.first.docId]
                val b = byId[pair.second.docId]
                if (a != null && b != null) Pair(a, b) else null
            }
            mixedExtra.value = mixedExtra.value?.docId?.let { byId[it] }
            masculineExtra.value = masculineExtra.value?.docId?.let { byId[it] }
        }
    }

    // --- Athlete Registration Profile ---

    fun saveAthleteProfile(
        fullName: String,
        whatsappPhone: String,
        category: String,
        position: String = "Ambos",
        level: String = "Intermédio",
        emailOverride: String? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val isExisting = _athleteProfile.value != null
            val effectiveEmail = emailOverride?.trim()?.takeIf { it.isNotBlank() } ?: userEmail
            val result = repository.saveProfile(
                userId = currentUserId,
                fullName = fullName,
                whatsappPhone = whatsappPhone,
                category = category,
                position = position,
                level = level,
                email = effectiveEmail,
                isExisting = isExisting
            )
            result.fold(
                onSuccess = { onSuccess() },
                onFailure = { onError(it.localizedMessage ?: "Erro ao guardar perfil.") }
            )
        }
    }

    fun enrollSelfFromProfile(
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val profile = _athleteProfile.value
        if (profile == null) {
            onError("Completa primeiro o teu Registo de Atleta no separador Clube.")
            return
        }
        addPlayer(
            name = profile.fullName,
            category = profile.category,
            whatsappPhone = profile.whatsappPhone,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    fun setAdminMode(admin: Boolean) {
        isAdminMode.value = admin
    }

    // --- Pre-fixed Pairs & Draw Generation (All gender combinations supported!) ---

    fun generatePairings(playersList: List<Player>, markAsDrawn: Boolean = true) {
        val activePlayers = playersList.take(32)
        if (activePlayers.isEmpty()) {
            mixedPairs.value = emptyList()
            masculinePairs.value = emptyList()
            mixedExtra.value = null
            masculineExtra.value = null
            fixedPairIds.value = emptySet()
            hasCompletedDraw.value = false
            return
        }

        val activePlayersMap = activePlayers.associateBy { it.docId }
        val fixedIdsSet = mutableSetOf<String>()
        val fixedMixedList = mutableListOf<Pair<Player, Player>>()
        val fixedMascList = mutableListOf<Pair<Player, Player>>()
        val fixedFemList = mutableListOf<Pair<Player, Player>>()

        for (player in activePlayers) {
            if (player.docId in fixedIdsSet) continue
            val partnerId = player.fixedPartnerId ?: continue
            val partner = activePlayersMap[partnerId] ?: continue
            if (partner.docId in fixedIdsSet || partner.fixedPartnerId != player.docId) continue

            fixedIdsSet.add(player.docId)
            fixedIdsSet.add(partner.docId)

            when {
                player.category != partner.category -> {
                    if (player.category == "Masculino") {
                        fixedMixedList.add(Pair(player, partner))
                    } else {
                        fixedMixedList.add(Pair(partner, player))
                    }
                }
                player.category == "Masculino" -> fixedMascList.add(Pair(player, partner))
                else -> fixedFemList.add(Pair(player, partner))
            }
        }
        fixedPairIds.value = fixedIdsSet

        // Unpaired active players
        val remainingActive = activePlayers.filter { it.docId !in fixedIdsSet }
        val remainingFemales = remainingActive.filter { it.category == "Feminino" }.shuffled().toMutableList()
        val remainingMales = remainingActive.filter { it.category == "Masculino" }.shuffled().toMutableList()

        // Mixed pairs (fixed mixed first, then random M+F)
        val mixedList = mutableListOf<Pair<Player, Player>>()
        mixedList.addAll(fixedMixedList)
        val randomMixedCount = minOf(remainingFemales.size, remainingMales.size)
        for (i in 0 until randomMixedCount) {
            mixedList.add(Pair(remainingMales.removeAt(0), remainingFemales.removeAt(0)))
        }

        // Male-Male pairs (fixed M+M first, then random M+M)
        val mascPairsPool = mutableListOf<Pair<Player, Player>>()
        mascPairsPool.addAll(fixedMascList)
        while (remainingMales.size >= 2) {
            mascPairsPool.add(Pair(remainingMales.removeAt(0), remainingMales.removeAt(0)))
        }

        // Female-Female pairs (fixed F+F first, then random F+F)
        val femPairsPool = mutableListOf<Pair<Player, Player>>()
        femPairsPool.addAll(fixedFemList)
        while (remainingFemales.size >= 2) {
            femPairsPool.add(Pair(remainingFemales.removeAt(0), remainingFemales.removeAt(0)))
        }

        val singleLeftoverFemales = remainingFemales.toList()
        val singleLeftoverMales = remainingMales.toList()

        // Courts 5-8 (Misto Draw: max 8 pairs)
        val activeMisto = mutableListOf<Pair<Player, Player>>()
        val waitingMisto = mutableListOf<Pair<Player, Player>>()

        if (mixedList.size >= 8) {
            activeMisto.addAll(mixedList.take(8))
            waitingMisto.addAll(mixedList.drop(8))
        } else {
            activeMisto.addAll(mixedList)
            // Keep pre-fixed F+F pairs together on Courts 5-8 or overflow to 1-4
            while (activeMisto.size < 8 && femPairsPool.isNotEmpty()) {
                activeMisto.add(femPairsPool.removeAt(0))
            }
            while (activeMisto.size < 8 && mascPairsPool.size > 8) {
                activeMisto.add(mascPairsPool.removeAt(mascPairsPool.lastIndex))
            }
            while (activeMisto.size < 8 && mascPairsPool.isNotEmpty() && (mascPairsPool.size + activeMisto.size > 8 || mascPairsPool.size > 8)) {
                activeMisto.add(mascPairsPool.removeAt(0))
            }
        }

        // Courts 1-4 (Masculino Draw: max 8 pairs)
        val mascDrawPairs = mutableListOf<Pair<Player, Player>>()
        mascDrawPairs.addAll(mascPairsPool)
        mascDrawPairs.addAll(femPairsPool)

        while (mascDrawPairs.size < 8 && waitingMisto.isNotEmpty()) {
            mascDrawPairs.add(waitingMisto.removeAt(0))
        }

        // If Misto still has empty slots and Masc has pairs, share excess
        while (activeMisto.size < 8 && mascDrawPairs.size > 8) {
            activeMisto.add(mascDrawPairs.removeAt(mascDrawPairs.lastIndex))
        }

        val activeMasc = mascDrawPairs.take(8)
        val waitingMasc = mascDrawPairs.drop(8)

        mixedPairs.value = activeMisto + waitingMisto
        masculinePairs.value = activeMasc + waitingMasc
        masculineCourtNumbers.value = listOf(1, 2, 3, 4)
        mixedCourtNumbers.value = listOf(5, 6, 7, 8)

        val allSingleLeftovers = singleLeftoverFemales + singleLeftoverMales
        mixedExtra.value = allSingleLeftovers.firstOrNull()
        masculineExtra.value = if (allSingleLeftovers.size > 1) allSingleLeftovers[1] else null
        if (markAsDrawn) {
            hasCompletedDraw.value = true
        }
    }

    fun shuffleCourts() {
        val currentPlayers = _allPlayers.value
        if (currentPlayers.isEmpty()) return
        if (masculinePairs.value.isEmpty() && mixedPairs.value.isEmpty()) {
            generatePairings(currentPlayers, markAsDrawn = true)
        }

        val currentMasc = masculinePairs.value
        val activeMasc = currentMasc.take(8).shuffled()
        val waitingMasc = currentMasc.drop(8)
        masculinePairs.value = activeMasc + waitingMasc
        masculineCourtNumbers.value = listOf(1, 2, 3, 4).shuffled()

        val currentMixed = mixedPairs.value
        val activeMixed = currentMixed.take(8).shuffled()
        val waitingMixed = currentMixed.drop(8)
        mixedPairs.value = activeMixed + waitingMixed
        mixedCourtNumbers.value = listOf(5, 6, 7, 8).shuffled()
        hasCompletedDraw.value = true
    }

    fun linkFixedPartner(
        player1: Player,
        player2: Player,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.linkFixedPartner(currentUserId, player1, player2, _allPlayers.value)
            result.fold(
                onSuccess = {
                    val updatedList = _allPlayers.value.map { p ->
                        when (p.docId) {
                            player1.docId -> p.copy(fixedPartnerId = player2.docId, fixedPartnerName = player2.name)
                            player2.docId -> p.copy(fixedPartnerId = player1.docId, fixedPartnerName = player1.name)
                            else -> if (p.fixedPartnerId == player1.docId || p.fixedPartnerId == player2.docId) {
                                p.copy(fixedPartnerId = null, fixedPartnerName = null)
                            } else p
                        }
                    }
                    generatePairings(updatedList, markAsDrawn = hasCompletedDraw.value)
                    onSuccess()
                },
                onFailure = { onError(it.localizedMessage ?: "Erro ao fixar dupla.") }
            )
        }
    }

    fun unlinkFixedPartner(
        player: Player,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = repository.unlinkFixedPartner(currentUserId, player, _allPlayers.value)
            result.fold(
                onSuccess = {
                    val updatedList = _allPlayers.value.map { p ->
                        if (p.docId == player.docId || p.docId == player.fixedPartnerId) {
                            p.copy(fixedPartnerId = null, fixedPartnerName = null)
                        } else p
                    }
                    generatePairings(updatedList, markAsDrawn = hasCompletedDraw.value)
                    onSuccess()
                },
                onFailure = { onError(it.localizedMessage ?: "Erro ao separar dupla.") }
            )
        }
    }

    fun swapPlayers(player1: Player, player2: Player) {
        val currentMascPairs = masculinePairs.value.map { it.copy() }.toMutableList()
        val currentMascExtra = masculineExtra.value
        val currentMixedPairs = mixedPairs.value.map { it.copy() }.toMutableList()
        val currentMixedExtra = mixedExtra.value

        val p1InMascPairsIdx = currentMascPairs.indexOfFirst { it.first.docId == player1.docId || it.second.docId == player1.docId }
        val p1InMascPairsIsFirst = if (p1InMascPairsIdx != -1) currentMascPairs[p1InMascPairsIdx].first.docId == player1.docId else false
        val p1InMascExtra = currentMascExtra?.docId == player1.docId

        val p1InMixedPairsIdx = currentMixedPairs.indexOfFirst { it.first.docId == player1.docId || it.second.docId == player1.docId }
        val p1InMixedPairsIsFirst = if (p1InMixedPairsIdx != -1) currentMixedPairs[p1InMixedPairsIdx].first.docId == player1.docId else false
        val p1InMixedExtra = currentMixedExtra?.docId == player1.docId

        val p2InMascPairsIdx = currentMascPairs.indexOfFirst { it.first.docId == player2.docId || it.second.docId == player2.docId }
        val p2InMascPairsIsFirst = if (p2InMascPairsIdx != -1) currentMascPairs[p2InMascPairsIdx].first.docId == player2.docId else false
        val p2InMascExtra = currentMascExtra?.docId == player2.docId

        val p2InMixedPairsIdx = currentMixedPairs.indexOfFirst { it.first.docId == player2.docId || it.second.docId == player2.docId }
        val p2InMixedPairsIsFirst = if (p2InMixedPairsIdx != -1) currentMixedPairs[p2InMixedPairsIdx].first.docId == player2.docId else false
        val p2InMixedExtra = currentMixedExtra?.docId == player2.docId

        var newMascExtra = currentMascExtra
        var newMixedExtra = currentMixedExtra

        fun setPlayerAtPosition(
            isMascPairs: Boolean, idx: Int, isFirst: Boolean, isMascExtra: Boolean,
            isMixedPairs: Boolean, idxMixed: Int, isFirstMixed: Boolean, isMixedExtra: Boolean,
            player: Player
        ) {
            if (isMascPairs && idx != -1) {
                val pair = currentMascPairs[idx]
                currentMascPairs[idx] = if (isFirst) Pair(player, pair.second) else Pair(pair.first, player)
            } else if (isMascExtra) {
                newMascExtra = player
            } else if (isMixedPairs && idxMixed != -1) {
                val pair = currentMixedPairs[idxMixed]
                currentMixedPairs[idxMixed] = if (isFirstMixed) Pair(player, pair.second) else Pair(pair.first, player)
            } else if (isMixedExtra) {
                newMixedExtra = player
            }
        }

        setPlayerAtPosition(
            p1InMascPairsIdx != -1, p1InMascPairsIdx, p1InMascPairsIsFirst, p1InMascExtra,
            p1InMixedPairsIdx != -1, p1InMixedPairsIdx, p1InMixedPairsIsFirst, p1InMixedExtra,
            player2
        )

        setPlayerAtPosition(
            p2InMascPairsIdx != -1, p2InMascPairsIdx, p2InMascPairsIsFirst, p2InMascExtra,
            p2InMixedPairsIdx != -1, p2InMixedPairsIdx, p2InMixedPairsIsFirst, p2InMixedExtra,
            player1
        )

        masculinePairs.value = currentMascPairs
        masculineExtra.value = newMascExtra
        mixedPairs.value = currentMixedPairs
        mixedExtra.value = newMixedExtra
    }

    fun getAssignedCourtMap(): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        val mascCourts = masculineCourtNumbers.value
        masculinePairs.value.take(8).forEachIndexed { idx, pair ->
            val court = mascCourts.getOrElse(idx / 2) { (idx / 2) + 1 }
            map[pair.first.docId] = court
            map[pair.second.docId] = court
        }
        val mixCourts = mixedCourtNumbers.value
        mixedPairs.value.take(8).forEachIndexed { idx, pair ->
            val court = mixCourts.getOrElse(idx / 2) { (idx / 2) + 5 }
            map[pair.first.docId] = court
            map[pair.second.docId] = court
        }
        return map
    }

    // --- Schedule Checks ---

    fun areInscriptionsOpen(): Boolean {
        val current = Calendar.getInstance()
        val saturdayGame = Calendar.getInstance()
        val dayOfWeek = current.get(Calendar.DAY_OF_WEEK)
        val daysToSaturday = (Calendar.SATURDAY - dayOfWeek + 7) % 7
        val correctedDays = if (daysToSaturday == 0 && (current.get(Calendar.HOUR_OF_DAY) > 10 || (current.get(Calendar.HOUR_OF_DAY) == 10 && current.get(Calendar.MINUTE) >= 30))) {
            7
        } else {
            daysToSaturday
        }
        saturdayGame.add(Calendar.DAY_OF_MONTH, correctedDays)
        saturdayGame.set(Calendar.HOUR_OF_DAY, 10)
        saturdayGame.set(Calendar.MINUTE, 30)
        saturdayGame.set(Calendar.SECOND, 0)
        saturdayGame.set(Calendar.MILLISECOND, 0)

        val openingTime = saturdayGame.clone() as Calendar
        openingTime.add(Calendar.DAY_OF_MONTH, -2)
        openingTime.set(Calendar.HOUR_OF_DAY, 15)
        openingTime.set(Calendar.MINUTE, 0)
        openingTime.set(Calendar.SECOND, 0)
        openingTime.set(Calendar.MILLISECOND, 0)

        return current.timeInMillis >= openingTime.timeInMillis && current.timeInMillis < saturdayGame.timeInMillis
    }

    fun getNextOpeningDateTime(): String {
        val current = Calendar.getInstance()
        val saturdayGame = Calendar.getInstance()
        val dayOfWeek = current.get(Calendar.DAY_OF_WEEK)
        val daysToSaturday = (Calendar.SATURDAY - dayOfWeek + 7) % 7
        val correctedDays = if (daysToSaturday == 0 && (current.get(Calendar.HOUR_OF_DAY) > 10 || (current.get(Calendar.HOUR_OF_DAY) == 10 && current.get(Calendar.MINUTE) >= 30))) {
            7
        } else {
            daysToSaturday
        }
        saturdayGame.add(Calendar.DAY_OF_MONTH, correctedDays)
        saturdayGame.set(Calendar.HOUR_OF_DAY, 10)
        saturdayGame.set(Calendar.MINUTE, 30)
        saturdayGame.set(Calendar.SECOND, 0)
        saturdayGame.set(Calendar.MILLISECOND, 0)

        val openingTime = saturdayGame.clone() as Calendar
        openingTime.add(Calendar.DAY_OF_MONTH, -2)
        openingTime.set(Calendar.HOUR_OF_DAY, 15)
        openingTime.set(Calendar.MINUTE, 0)
        openingTime.set(Calendar.SECOND, 0)
        openingTime.set(Calendar.MILLISECOND, 0)

        val monthNames = arrayOf("Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez")
        return "Quinta-feira, ${openingTime.get(Calendar.DAY_OF_MONTH)} de ${monthNames[openingTime.get(Calendar.MONTH)]} às 15:00"
    }

    // --- Inscriptions CRUD ---

    fun addPlayer(
        name: String,
        category: String = "Masculino",
        whatsappPhone: String? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val normalizedName = name.trim().replace(Regex("\\s+"), " ")
        if (normalizedName.isEmpty()) {
            onError("Por favor, introduza um nome válido.")
            return
        }
        if (!areInscriptionsOpen() && !isScheduleBypassed.value) {
            onError("⚠️ Inscrições Fechadas! Abrem apenas às quintas-feiras às 15:00 (Missa de Sábado).")
            return
        }

        val normalizedKey = normalizedName.lowercase()
        if (!inFlightPlayerNames.add(normalizedKey)) {
            return
        }

        viewModelScope.launch {
            try {
                val list = _allPlayers.value
                if (list.any { it.name.trim().replace(Regex("\\s+"), " ").equals(normalizedName, ignoreCase = true) }) {
                    onError("Este jogador já se encontra inscrito!")
                    return@launch
                }
                val result = repository.addInscription(
                    userId = currentUserId,
                    name = normalizedName,
                    category = category,
                    whatsappPhone = whatsappPhone
                )
                result.fold(
                    onSuccess = { onSuccess() },
                    onFailure = { onError(it.localizedMessage ?: "Erro ao inscrever jogador.") }
                )
            } finally {
                inFlightPlayerNames.remove(normalizedKey)
            }
        }
    }

    fun removePlayer(player: Player) {
        viewModelScope.launch {
            repository.removeInscription(currentUserId, player, _allPlayers.value)
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            hasCompletedDraw.value = false
            repository.clearAllInscriptions(currentUserId, _allPlayers.value)
        }
    }

    fun loadSamplePlayers() {
        viewModelScope.launch {
            hasCompletedDraw.value = false
            repository.clearAllInscriptions(currentUserId, _allPlayers.value)
            val samples = listOf(
                Triple("Ana Silva", "Feminino", "923100001"),
                Triple("Maria Guerreiro", "Feminino", "923100002"),
                Triple("Clara Lopes", "Feminino", "923100003"),
                Triple("Rita Fonseca", "Feminino", "923100004"),
                Triple("Sofia Bento", "Feminino", "923100005"),
                Triple("Juliana Castro", "Feminino", "923100006"),
                Triple("Joana Rebelo", "Feminino", "923100007"),
                Triple("Inês Ramos", "Feminino", "923100008"),
                Triple("Mariana Costa", "Feminino", "923100009"),
                Triple("Beatriz Lima", "Feminino", "923100010"),
                Triple("Carolina Santos", "Feminino", "923100011"),
                Triple("Diana Oliveira", "Feminino", "923100012"),
                Triple("Filipa Mendes", "Feminino", "923100013"),
                Triple("Joana Pinto", "Feminino", "923100014"),
                Triple("Marta Fernandes", "Feminino", "923100015"),
                Triple("Gabriela Castro", "Feminino", "923100016"),
                Triple("Ivan Silva", "Masculino", "923200001"),
                Triple("José Carlos", "Masculino", "923200002"),
                Triple("João Paulo", "Masculino", "923200003"),
                Triple("Rui Santos", "Masculino", "923200004"),
                Triple("Miguel Oliveira", "Masculino", "923200005"),
                Triple("Luís Fernandes", "Masculino", "923200006"),
                Triple("Bruno Santos", "Masculino", "923200007"),
                Triple("Tiago Pinto", "Masculino", "923200008"),
                Triple("Nuno Martins", "Masculino", "923200009"),
                Triple("Vasco Lima", "Masculino", "923200010"),
                Triple("Jorge Rocha", "Masculino", "923200011"),
                Triple("Gonçalo Rebelo", "Masculino", "923200012"),
                Triple("Filipe Abreu", "Masculino", "923200013"),
                Triple("José Neto", "Masculino", "923200014"),
                Triple("Nelson Varela", "Masculino", "923200015"),
                Triple("André Cruz", "Masculino", "923200016"),
                Triple("Rafael Neves", "Masculino", "923300001"),
                Triple("Daniel Marques", "Masculino", "923300002"),
                Triple("Patrícia Cruz", "Feminino", "923300003")
            )
            repository.addInscriptionsBatch(currentUserId, samples)
        }
    }

    // --- Winner Hall of Fame Operations ---

    fun addWinner(title: String, date: String, p1: String, p2: String, score: String, imageUri: String?) {
        viewModelScope.launch {
            repository.addWinner(
                userId = currentUserId,
                title = title,
                date = date,
                player1 = p1,
                player2 = p2,
                score = score,
                imageUri = imageUri
            )
        }
    }

    fun removeWinner(winner: Winner) {
        viewModelScope.launch {
            repository.removeWinner(currentUserId, winner.docId)
        }
    }

    fun clearWinners() {
        viewModelScope.launch {
            defaultWinnersSeeded = true
            repository.clearWinners(currentUserId, _allWinners.value)
        }
    }

    private suspend fun loadDefaultWinners() {
        repository.addWinner(
            userId = currentUserId,
            title = "Super Finalistas - Campo 4 🏆",
            date = "Sábado Passado",
            player1 = "Sérgio Miranda",
            player2 = "Vânio Guerreiro",
            score = "6-4",
            imageUri = null
        )
        repository.addWinner(
            userId = currentUserId,
            title = "Campeões da Missa Principal",
            date = "Sábado, 9 de Maio",
            player1 = "Ivan Silva",
            player2 = "José Carlos",
            score = "6-3",
            imageUri = null
        )
    }

    // --- Gemini WhatsApp Chatbot Operations ---

    fun sendBotPrompt(rawPrompt: String) {
        val trimmed = rawPrompt.trim()
        if (trimmed.isEmpty() || _isBotThinking.value) return

        viewModelScope.launch {
            _botError.value = null
            _isBotThinking.value = true
            repository.addBotMessage(
                userId = currentUserId,
                sender = "user",
                text = trimmed
            )

            try {
                val playersSnapshot = _allPlayers.value
                val courtLookup = getAssignedCourtMap()
                val decision = botEngine.processMessage(
                    userMessage = trimmed,
                    currentUserDisplayName = _athleteProfile.value?.fullName ?: userEmail,
                    saturdayDate = WhatsAppLauncher.computeSaturdayDateString(),
                    isInscriptionsOpen = areInscriptionsOpen() || isScheduleBypassed.value,
                    players = playersSnapshot,
                    courtLookup = courtLookup
                )

                var actionSummary: String? = null
                var updatedPlayersList = playersSnapshot

                if (decision.actionType == "ADD_PLAYERS" && decision.playersToAdd.isNotEmpty()) {
                    val existingNames = playersSnapshot.map { it.name.trim().lowercase() }.toMutableSet()
                    val newEntries = decision.playersToAdd.filter { candidate ->
                        val norm = candidate.name.trim().lowercase()
                        norm.isNotEmpty() && existingNames.add(norm)
                    }.map { Triple(it.name, it.category, it.phone) }

                    if (newEntries.isNotEmpty()) {
                        val batchRes = repository.addInscriptionsBatch(currentUserId, newEntries)
                        batchRes.onSuccess { count ->
                            if (count > 0) {
                                actionSummary = "+$count jogador(es) adicionados à lista de sábado"
                                val now = System.currentTimeMillis()
                                updatedPlayersList = playersSnapshot + newEntries.mapIndexed { idx, t ->
                                    Player(
                                        docId = "temp_$idx",
                                        userId = currentUserId,
                                        name = t.first,
                                        category = t.second,
                                        whatsappPhone = t.third,
                                        inscribedAtMs = now + idx
                                    )
                                }
                            }
                        }
                    } else {
                        actionSummary = "Todos os jogadores mencionados já estavam na lista"
                    }
                } else if (decision.actionType == "CHECK_STATUS" && !decision.checkedPlayerName.isNullOrBlank()) {
                    actionSummary = "Verificação de estado: ${decision.checkedPlayerName}"
                } else if (decision.actionType == "GENERATE_LIST" || decision.actionType == "BROADCAST_CONFIRMATIONS") {
                    actionSummary = "Mensagem WhatsApp pronta a enviar"
                }

                val broadcastText = decision.whatsappBroadcastText
                    ?: if (decision.actionType == "GENERATE_LIST" || decision.actionType == "ADD_PLAYERS") {
                        WhatsAppLauncher.buildFullInscriptionsWhatsAppList(
                            players = updatedPlayersList,
                            saturdayDate = WhatsAppLauncher.computeSaturdayDateString()
                        )
                    } else null

                repository.addBotMessage(
                    userId = currentUserId,
                    sender = "bot",
                    text = decision.reply,
                    actionSummary = actionSummary,
                    whatsappBroadcastText = broadcastText
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "WhatsApp Bot AI timed out", e)
                _botError.value = "O Bot demorou demasiado a responder. Tenta novamente."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "WhatsApp Bot AI failed", e)
                _botError.value = e.localizedMessage ?: "Falha na comunicação com o Bot IA."
            } finally {
                _isBotThinking.value = false
            }
        }
    }

    fun markPlayersNotified(docIds: List<String>) {
        viewModelScope.launch {
            repository.markNotified(currentUserId, docIds)
        }
    }

    fun clearBotHistory() {
        viewModelScope.launch {
            _botError.value = null
            repository.clearBotMessages(currentUserId, _botMessages.value)
        }
    }

    fun dismissBotError() {
        _botError.value = null
    }
}
