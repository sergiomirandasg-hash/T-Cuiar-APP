package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Player
import com.example.ui.theme.*
import com.example.ui.viewmodel.PadelViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DuplasTab(
    players: List<Player>,
    viewModel: PadelViewModel,
    isAdminMode: Boolean,
    hasCompletedDraw: Boolean
) {
    val mixedPairs by viewModel.mixedPairs.collectAsStateWithLifecycle()
    val mixedExtra by viewModel.mixedExtra.collectAsStateWithLifecycle()
    val masculinePairs by viewModel.masculinePairs.collectAsStateWithLifecycle()
    val masculineExtra by viewModel.masculineExtra.collectAsStateWithLifecycle()
    val masculineCourtNumbers by viewModel.masculineCourtNumbers.collectAsStateWithLifecycle()
    val mixedCourtNumbers by viewModel.mixedCourtNumbers.collectAsStateWithLifecycle()
    val fixedPairIds by viewModel.fixedPairIds.collectAsStateWithLifecycle()

    var subTabState by rememberSaveable { mutableStateOf(0) } // 0: Masculino (C1-4), 1: Misto (C5-8)
    var selectedPlayer by remember { mutableStateOf<Player?>(null) }

    // Pre-fix pairs dialog state directly in DuplasTab prior to Sorteio
    var showPreFixManager by remember { mutableStateOf(false) }
    var preFixPickFirst by remember { mutableStateOf<Player?>(null) }

    // Sorteio Animation state
    var isDrawing by remember { mutableStateOf(false) }
    var activeDrawMode by remember { mutableStateOf("DUPLAS") } // "DUPLAS" or "CAMPOS"
    var drawProgress by remember { mutableStateOf(0f) }
    var rouletteText by remember { mutableStateOf("A baralhar atletas...") }
    var revealGeneration by remember { mutableStateOf(0) }
    var revealedCourts by remember { mutableStateOf(4) }
    val diceRotation = remember { Animatable(0f) }
    val courtSpinRotation = remember { Animatable(0f) }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(isAdminMode) {
        if (!isAdminMode) {
            selectedPlayer = null
            showPreFixManager = false
            preFixPickFirst = null
        }
    }

    // Compute distinct pre-fixed pairs from players list
    val activePlayers = remember(players) { players.take(32) }
    val preFixedPairs = remember(activePlayers) {
        val byId = activePlayers.associateBy { it.docId }
        val seen = mutableSetOf<String>()
        buildList {
            for (p in activePlayers) {
                if (p.docId in seen) continue
                val pid = p.fixedPartnerId ?: continue
                val partner = byId[pid] ?: continue
                if (partner.fixedPartnerId == p.docId && partner.docId !in seen) {
                    seen.add(p.docId)
                    seen.add(partner.docId)
                    add(Pair(p, partner))
                }
            }
        }
    }

    // Staggered reveal animation whenever a draw completes
    LaunchedEffect(revealGeneration) {
        if (revealGeneration > 0) {
            revealedCourts = 0
            for (c in 1..4) {
                delay(110L)
                revealedCourts = c
            }
        } else {
            revealedCourts = 4
        }
    }

    val onPlayerClick: (Player) -> Unit = { player ->
        if (isAdminMode && !isDrawing) {
            val currentSelected = selectedPlayer
            if (currentSelected == null) {
                selectedPlayer = player
            } else if (currentSelected.docId == player.docId) {
                selectedPlayer = null
            } else {
                viewModel.swapPlayers(currentSelected, player)
                Toast.makeText(
                    context,
                    "Troca efetuada: ${currentSelected.name} 🔄 ${player.name}",
                    Toast.LENGTH_SHORT
                ).show()
                selectedPlayer = null
            }
        }
    }

    if (!isAdminMode && !hasCompletedDraw) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "DISTRIBUIÇÃO DE DUPLAS & CAMPOS",
                    style = Typography.labelMedium,
                    color = ElectricTeal
                )
                Text(
                    text = "Sorteios da Missa de Sábado",
                    style = Typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = WarmWhite
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(DarkSurface)
                    .border(1.dp, ElectricTeal.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(32.dp)
                    .testTag("user_mode_draw_locked_card"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(ElectricTeal.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Sorteio pendente",
                            tint = ElectricTeal,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Text(
                        text = "Sorteio Ainda Não Realizado",
                        style = Typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = WarmWhite,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "As duplas e os campos ficarão visíveis aqui após o administrador realizar o sorteio.",
                        style = Typography.bodyMedium,
                        color = SoftGray,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Two Distinct Draw Controls (Admin only) or Read-Only Banner (User Mode)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text(
                    text = "DISTRIBUIÇÃO DE DUPLAS & CAMPOS",
                    style = Typography.labelMedium,
                    color = PadelLime
                )
                Text(
                    text = "Sorteios da Missa de Sábado",
                    style = Typography.titleLarge.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    color = WarmWhite
                )
            }

            if (isAdminMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                Button(
                    onClick = {
                        if (players.isEmpty()) {
                            Toast.makeText(context, "Inscreve jogadores para sortear as duplas!", Toast.LENGTH_SHORT).show()
                        } else if (!isDrawing) {
                            selectedPlayer = null
                            activeDrawMode = "DUPLAS"
                            scope.launch {
                                isDrawing = true
                                drawProgress = 0f
                                val poolNames = activePlayers.map { it.name }.ifEmpty { listOf("Atleta") }
                                val steps = 16
                                for (i in 1..steps) {
                                    val targetAngle = i * 90f
                                    launch {
                                        diceRotation.animateTo(
                                            targetValue = targetAngle,
                                            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)
                                        )
                                    }
                                    val pA = poolNames.random()
                                    val pB = poolNames.random()
                                    rouletteText = "Dupla: $pA & $pB"
                                    drawProgress = i / steps.toFloat()
                                    delay(95L)
                                }
                                viewModel.generatePairings(players)
                                isDrawing = false
                                revealGeneration++
                                Toast.makeText(
                                    context,
                                    "Duplas sorteadas! (${preFixedPairs.size} fixa(s) mantida(s)) 🎲",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = !isDrawing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PadelLime,
                        contentColor = DarkBackground,
                        disabledContainerColor = PadelLime.copy(alpha = 0.6f),
                        disabledContentColor = DarkBackground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shuffle_pairs_btn")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Casino,
                            contentDescription = "Sortear Duplas",
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(diceRotation.value)
                        )
                        Text(
                            text = if (isDrawing && activeDrawMode == "DUPLAS") "A Sortear..." else "Sortear Duplas",
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }

                Button(
                    onClick = {
                        if (players.isEmpty()) {
                            Toast.makeText(context, "Inscreve jogadores para sortear os campos!", Toast.LENGTH_SHORT).show()
                        } else if (!isDrawing) {
                            selectedPlayer = null
                            activeDrawMode = "CAMPOS"
                            scope.launch {
                                isDrawing = true
                                drawProgress = 0f
                                val formedPairs = (masculinePairs.take(8) + mixedPairs.take(8))
                                val pairLabels = formedPairs.map { "${it.first.name} & ${it.second.name}" }
                                    .ifEmpty { activePlayers.map { it.name } }
                                val steps = 14
                                for (i in 1..steps) {
                                    val targetAngle = i * 90f
                                    launch {
                                        courtSpinRotation.animateTo(
                                            targetValue = targetAngle,
                                            animationSpec = tween(durationMillis = 85, easing = FastOutSlowInEasing)
                                        )
                                    }
                                    val campoPreview = ((i - 1) % 8) + 1
                                    rouletteText = "Campo $campoPreview -> ${pairLabels.random()}"
                                    drawProgress = i / steps.toFloat()
                                    delay(90L)
                                }
                                viewModel.shuffleCourts()
                                isDrawing = false
                                revealGeneration++
                                Toast.makeText(
                                    context,
                                    "Campos sorteados para os jogos de hoje! 🏟️",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    enabled = !isDrawing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricTeal,
                        contentColor = DarkBackground,
                        disabledContainerColor = ElectricTeal.copy(alpha = 0.6f),
                        disabledContentColor = DarkBackground
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("shuffle_courts_btn")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = "Sortear Campos",
                            modifier = Modifier
                                .size(18.dp)
                                .rotate(courtSpinRotation.value)
                        )
                        Text(
                            text = if (isDrawing && activeDrawMode == "CAMPOS") "A Sortear..." else "Sortear Campos",
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElectricTeal.copy(alpha = 0.12f))
                        .border(1.dp, ElectricTeal.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("user_mode_readonly_banner"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Consulta Pós-Sorteio",
                        tint = ElectricTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Modo Utilizador • Consulta pós-sorteio (apenas leitura)",
                        style = Typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = WarmWhite
                    )
                }
            }
        }

        // Pre-fix Pairs Prior to Sorteio Card (Admin Mode only)
        if (isAdminMode) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = ElectricTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Duplas Pré-Fixadas (${preFixedPairs.size})",
                                    style = Typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = WarmWhite
                                )
                                Text(
                                    text = "Mantidas juntas antes e durante o sorteio",
                                    style = Typography.bodySmall,
                                    color = SoftGray
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (activePlayers.size < 2) {
                                    Toast.makeText(context, "Precisas de pelo menos 2 jogadores inscritos.", Toast.LENGTH_SHORT).show()
                                } else {
                                    preFixPickFirst = null
                                    showPreFixManager = true
                                }
                            },
                            border = androidx.compose.foundation.BorderStroke(1.dp, ElectricTeal),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("open_prefix_pairs_btn")
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = ElectricTeal, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pré-Fixar", color = ElectricTeal, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    if (preFixedPairs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            preFixedPairs.forEach { (p1, p2) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(DarkCardSurface)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "🔒 ${p1.name} & ${p2.name}",
                                        style = Typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = PadelLime,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            viewModel.unlinkFixedPartner(
                                                player = p1,
                                                onSuccess = {
                                                    Toast.makeText(context, "Dupla separada.", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LinkOff,
                                            contentDescription = "Remover dupla fixa",
                                            tint = AlertGold,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated Draw Arena Card
        AnimatedVisibility(
            visible = isDrawing,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val animatedProgress by animateFloatAsState(
                targetValue = drawProgress,
                animationSpec = tween(durationMillis = 85),
                label = "DrawProgress"
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        color = if (activeDrawMode == "CAMPOS") ElectricTeal else PadelLime,
                        shape = RoundedCornerShape(14.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (activeDrawMode == "CAMPOS") {
                            "🏟️ A SORTEAR OS CAMPOS DO DIA..."
                        } else {
                            "🎲 A SORTEAR AS DUPLAS..."
                        },
                        style = Typography.labelMedium.copy(letterSpacing = 1.2.sp),
                        color = if (activeDrawMode == "CAMPOS") ElectricTeal else PadelLime
                    )
                    Text(
                        text = rouletteText,
                        style = Typography.titleLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold),
                        color = WarmWhite,
                        textAlign = TextAlign.Center
                    )
                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = if (activeDrawMode == "CAMPOS") ElectricTeal else PadelLime,
                        trackColor = DarkBackground,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }

        // Manual Swap Banner (Admin Mode only)
        AnimatedVisibility(
            visible = isAdminMode && selectedPlayer != null && !isDrawing,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PadelLime.copy(alpha = 0.15f))
                    .border(1.dp, PadelLime.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Trocar",
                        tint = PadelLime,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = buildAnnotatedString {
                            append("A trocar: ")
                            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = PadelLime)) {
                                append(selectedPlayer?.name ?: "")
                            }
                            append(". Toca noutro jogador para trocar.")
                        },
                        style = Typography.bodyMedium,
                        color = WarmWhite
                    )
                }
                IconButton(onClick = { selectedPlayer = null }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancelar troca",
                        tint = SoftGray,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Category sub-tabs
        TabRow(
            selectedTabIndex = subTabState,
            containerColor = DarkSurface,
            contentColor = if (subTabState == 0) CategoryBlue else PadelLime,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
        ) {
            Tab(
                selected = subTabState == 0,
                onClick = { subTabState = 0 },
                text = {
                    Text(
                        "Masculino (Campos 1-4)",
                        style = Typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (subTabState == 0) CategoryBlue else SoftGray
                    )
                }
            )
            Tab(
                selected = subTabState == 1,
                onClick = { subTabState = 1 },
                text = {
                    Text(
                        "Misto (Campos 5-8)",
                        style = Typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (subTabState == 1) PadelLime else SoftGray
                    )
                }
            )
        }

        if (players.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(DarkSurface)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = SoftGray, modifier = Modifier.size(48.dp))
                    Text("Sem Jogadores Disponíveis", style = Typography.titleLarge, color = WarmWhite)
                    Text(
                        text = "Inscreve jogadores na aba Inscrições ou via Bot WhatsApp para gerar os campos.",
                        style = Typography.bodyMedium,
                        color = SoftGray,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (subTabState == 0) {
                    items(4) { courtIndex ->
                        val courtNum = courtIndex + 1
                        val slotIndex = masculineCourtNumbers.indexOf(courtNum).let { if (it == -1) courtIndex else it }
                        val pairA = masculinePairs.getOrNull(slotIndex * 2)
                        val pairB = masculinePairs.getOrNull(slotIndex * 2 + 1)

                        AnimatedVisibility(
                            visible = !isDrawing && courtIndex < revealedCourts,
                            enter = fadeIn(tween(220)) + scaleIn(
                                initialScale = 0.94f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            )
                        ) {
                            CourtCard(
                                courtNum = courtNum,
                                pairA = pairA,
                                pairB = pairB,
                                categoryLabel = "Masculino",
                                fixedPairIds = fixedPairIds,
                                selectedPlayer = selectedPlayer,
                                isInteractive = isAdminMode,
                                onPlayerClick = onPlayerClick
                            )
                        }
                    }

                    masculineExtra?.let { extra ->
                        item {
                            ExtraPlayerCard(
                                player = extra,
                                selectedPlayer = selectedPlayer,
                                isInteractive = isAdminMode,
                                onPlayerClick = onPlayerClick
                            )
                        }
                    }

                    if (masculinePairs.size > 8) {
                        item {
                            WaitingPairsSection(
                                pairs = masculinePairs.drop(8),
                                selectedPlayer = selectedPlayer,
                                isInteractive = isAdminMode,
                                onPlayerClick = onPlayerClick
                            )
                        }
                    }
                } else {
                    items(4) { courtIndex ->
                        val courtNum = courtIndex + 5
                        val slotIndex = mixedCourtNumbers.indexOf(courtNum).let { if (it == -1) courtIndex else it }
                        val pairA = mixedPairs.getOrNull(slotIndex * 2)
                        val pairB = mixedPairs.getOrNull(slotIndex * 2 + 1)

                        AnimatedVisibility(
                            visible = !isDrawing && courtIndex < revealedCourts,
                            enter = fadeIn(tween(220)) + scaleIn(
                                initialScale = 0.94f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                            )
                        ) {
                            CourtCard(
                                courtNum = courtNum,
                                pairA = pairA,
                                pairB = pairB,
                                categoryLabel = "Misto",
                                fixedPairIds = fixedPairIds,
                                selectedPlayer = selectedPlayer,
                                isInteractive = isAdminMode,
                                onPlayerClick = onPlayerClick
                            )
                        }
                    }

                    mixedExtra?.let { extra ->
                        item {
                            ExtraPlayerCard(
                                player = extra,
                                selectedPlayer = selectedPlayer,
                                isInteractive = isAdminMode,
                                onPlayerClick = onPlayerClick
                            )
                        }
                    }

                    if (mixedPairs.size > 8) {
                        item {
                            WaitingPairsSection(
                                pairs = mixedPairs.drop(8),
                                selectedPlayer = selectedPlayer,
                                isInteractive = isAdminMode,
                                onPlayerClick = onPlayerClick
                            )
                        }
                    }
                }
            }
        }
    }

    // Two-step Pre-Fix Dialog inside DuplasTab (Admin only)
    if (isAdminMode && showPreFixManager) {
        val currentFirst = preFixPickFirst
        if (currentFirst == null) {
            val freePlayers = activePlayers.filter { it.fixedPartnerId == null }
            AlertDialog(
                onDismissRequest = { showPreFixManager = false },
                title = {
                    Text(
                        text = "1º Jogador da Dupla Fixa",
                        style = Typography.titleLarge,
                        color = PadelLime,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Seleciona o primeiro jogador para pré-fixar antes do sorteio:",
                            style = Typography.bodyMedium,
                            color = WarmWhite
                        )
                        if (freePlayers.size < 2) {
                            Text(
                                text = "Não existem pelo menos 2 jogadores livres na lista principal (Top 32).",
                                style = Typography.bodyMedium,
                                color = SoftGray
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    count = freePlayers.size,
                                    key = { i -> freePlayers[i].docId }
                                ) { i ->
                                    val candidate = freePlayers[i]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(DarkCardSurface)
                                            .clickable { preFixPickFirst = candidate }
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${candidate.name} (${if (candidate.category == "Feminino") "♀" else "♂"})",
                                            style = Typography.bodyLarge,
                                            color = WarmWhite,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = PadelLime)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showPreFixManager = false }) {
                        Text("Fechar", color = SoftGray)
                    }
                },
                containerColor = DarkSurface,
                shape = RoundedCornerShape(16.dp)
            )
        } else {
            PreFixPartnerDialog(
                anchorPlayer = currentFirst,
                allPlayers = activePlayers,
                onDismiss = {
                    preFixPickFirst = null
                    showPreFixManager = false
                },
                onSelectPartner = { second ->
                    viewModel.linkFixedPartner(
                        player1 = currentFirst,
                        player2 = second,
                        onSuccess = {
                            Toast.makeText(
                                context,
                                "Dupla pré-fixada: ${currentFirst.name} & ${second.name} 🔒",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onError = { err ->
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    )
                    preFixPickFirst = null
                    showPreFixManager = false
                }
            )
        }
    }
}

@Composable
fun CourtCard(
    courtNum: Int,
    pairA: Pair<Player, Player>?,
    pairB: Pair<Player, Player>?,
    categoryLabel: String,
    fixedPairIds: Set<String>,
    selectedPlayer: Player?,
    isInteractive: Boolean = true,
    onPlayerClick: (Player) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(PadelLime),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$courtNum",
                            style = Typography.labelMedium.copy(fontWeight = FontWeight.Black),
                            color = DarkBackground
                        )
                    }
                    Text(
                        text = "CAMPO $courtNum",
                        style = Typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = WarmWhite
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (categoryLabel == "Misto") ElectricTeal.copy(alpha = 0.15f) else CategoryBlue.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = categoryLabel.uppercase(),
                        style = Typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (categoryLabel == "Misto") ElectricTeal else CategoryBlue
                    )
                }
            }

            HorizontalDivider(color = DarkCardSurface, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PairSlotBox(
                    label = "Dupla A",
                    pair = pairA,
                    fixedPairIds = fixedPairIds,
                    selectedPlayer = selectedPlayer,
                    isInteractive = isInteractive,
                    onPlayerClick = onPlayerClick,
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(DarkCardSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "VS",
                        style = Typography.labelMedium.copy(fontWeight = FontWeight.Black),
                        color = PadelLime
                    )
                }

                PairSlotBox(
                    label = "Dupla B",
                    pair = pairB,
                    fixedPairIds = fixedPairIds,
                    selectedPlayer = selectedPlayer,
                    isInteractive = isInteractive,
                    onPlayerClick = onPlayerClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PairSlotBox(
    label: String,
    pair: Pair<Player, Player>?,
    fixedPairIds: Set<String>,
    selectedPlayer: Player?,
    isInteractive: Boolean,
    onPlayerClick: (Player) -> Unit,
    modifier: Modifier = Modifier
) {
    val isPairFixed = pair != null &&
        pair.first.docId in fixedPairIds &&
        pair.second.docId in fixedPairIds &&
        pair.first.fixedPartnerId == pair.second.docId

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(DarkCardSurface)
            .border(
                width = if (isPairFixed) 1.dp else 0.dp,
                color = if (isPairFixed) ElectricTeal.copy(alpha = 0.6f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(10.dp)
    ) {
        if (pair != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, style = Typography.labelSmall, color = SoftGray)
                    if (isPairFixed) {
                        Text(
                            text = "🔒 FIXA",
                            style = Typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 9.sp),
                            color = ElectricTeal
                        )
                    }
                }

                PairPlayerButton(
                    player = pair.first,
                    isSelected = selectedPlayer?.docId == pair.first.docId,
                    isInteractive = isInteractive,
                    onClick = { onPlayerClick(pair.first) }
                )

                Text(
                    text = "&",
                    style = Typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = PadelLime
                )

                PairPlayerButton(
                    player = pair.second,
                    isSelected = selectedPlayer?.docId == pair.second.docId,
                    isInteractive = isInteractive,
                    onClick = { onPlayerClick(pair.second) }
                )
            }
        } else {
            Text(
                text = "Vaga Disponível",
                style = Typography.bodyMedium,
                color = SoftGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PairPlayerButton(
    player: Player,
    isSelected: Boolean,
    isInteractive: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isInteractive) Modifier.minimumInteractiveComponentSize() else Modifier)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) PadelLime.copy(alpha = 0.2f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (isSelected) PadelLime else Color.Transparent,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(enabled = isInteractive, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = player.name,
            style = Typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = if (isSelected) PadelLime else WarmWhite,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ExtraPlayerCard(
    player: Player,
    selectedPlayer: Player?,
    isInteractive: Boolean = true,
    onPlayerClick: (Player) -> Unit
) {
    val isSelected = selectedPlayer?.docId == player.docId
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isSelected) PadelLime else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(enabled = isInteractive) { onPlayerClick(player) }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) PadelLime.copy(alpha = 0.15f) else AlertGold.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSelected) Icons.Default.SwapHoriz else Icons.Default.Info,
                    contentDescription = null,
                    tint = if (isSelected) PadelLime else AlertGold
                )
            }
            Column {
                Text(
                    text = "Suplente do Sorteio (Sem Par)",
                    style = Typography.labelMedium,
                    color = if (isSelected) PadelLime else AlertGold
                )
                Text(
                    text = player.name,
                    style = Typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (isSelected) PadelLime else WarmWhite
                )
            }
        }
    }
}

@Composable
fun WaitingPairsSection(
    pairs: List<Pair<Player, Player>>,
    selectedPlayer: Player?,
    isInteractive: Boolean = true,
    onPlayerClick: (Player) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Duplas em Fila de Espera (${pairs.size})",
                style = Typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = WarmWhite
            )

            pairs.forEachIndexed { index, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DarkCardSurface)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Dupla Extra #${index + 1}",
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isSelFirst = selectedPlayer?.docId == pair.first.docId
                        Text(
                            text = pair.first.name,
                            style = Typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelFirst) PadelLime else WarmWhite,
                            modifier = Modifier
                                .then(if (isInteractive) Modifier.minimumInteractiveComponentSize() else Modifier)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSelFirst) PadelLime.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable(enabled = isInteractive) { onPlayerClick(pair.first) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Text(text = "&", color = PadelLime, style = Typography.bodyMedium)
                        val isSelSecond = selectedPlayer?.docId == pair.second.docId
                        Text(
                            text = pair.second.name,
                            style = Typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelSecond) PadelLime else WarmWhite,
                            modifier = Modifier
                                .then(if (isInteractive) Modifier.minimumInteractiveComponentSize() else Modifier)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSelSecond) PadelLime.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable(enabled = isInteractive) { onPlayerClick(pair.second) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
