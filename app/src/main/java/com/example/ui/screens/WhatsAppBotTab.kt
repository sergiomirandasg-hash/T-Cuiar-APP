package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.WhatsAppLauncher
import com.example.data.BotChatMessage
import com.example.data.Player
import com.example.ui.theme.*
import com.example.ui.viewmodel.PadelViewModel

private val WhatsAppGreen = Color(0xFF25D366)

@Composable
fun WhatsAppBotTab(
    players: List<Player>,
    viewModel: PadelViewModel
) {
    val messages by viewModel.botMessages.collectAsStateWithLifecycle()
    val isThinking by viewModel.isBotThinking.collectAsStateWithLifecycle()
    val botError by viewModel.botError.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showPasteListDialog by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val saturdayDate = remember { WhatsAppLauncher.computeSaturdayDateString() }
    val mascPairsState by viewModel.masculinePairs.collectAsStateWithLifecycle()
    val mixedPairsState by viewModel.mixedPairs.collectAsStateWithLifecycle()
    val mascCourtsState by viewModel.masculineCourtNumbers.collectAsStateWithLifecycle()
    val mixedCourtsState by viewModel.mixedCourtNumbers.collectAsStateWithLifecycle()
    val courtMap = remember(players, mascPairsState, mixedPairsState, mascCourtsState, mixedCourtsState) {
        viewModel.getAssignedCourtMap()
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(WhatsAppGreen.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Chat,
                            contentDescription = "Bot WhatsApp",
                            tint = WhatsAppGreen
                        )
                    }
                    Column {
                        Text(
                            text = "BOT WHATSAPP • TA CUIAR",
                            style = Typography.labelMedium,
                            color = WhatsAppGreen
                        )
                        Text(
                            text = "Lista & Confirmações de Sábado",
                            style = Typography.titleLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = WarmWhite
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.clearBotHistory() },
                    modifier = Modifier.testTag("clear_bot_chat_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Limpar conversa",
                        tint = SoftGray
                    )
                }
            }
        }

        // Quick Action Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(
                onClick = { showPasteListDialog = true },
                label = { Text("Colar Lista WA", color = WarmWhite, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null, tint = PadelLime, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = DarkSurface),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("bot_paste_list_chip")
            )

            AssistChip(
                onClick = {
                    viewModel.sendBotPrompt(
                        "Cria e formata a lista oficial de inscrições atualizada para enviar no grupo do WhatsApp."
                    )
                },
                label = { Text("Criar Lista WA", color = WarmWhite, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.FormatListNumbered, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = DarkSurface),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("bot_generate_list_chip")
            )

            AssistChip(
                onClick = {
                    viewModel.sendBotPrompt(
                        "Verifica e informa quais jogadores estão confirmados para os jogos de sábado (Top 32) e quem está na reserva."
                    )
                },
                label = { Text("Confirmados Sábado", color = WarmWhite, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Default.Verified, contentDescription = null, tint = ElectricTeal, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = DarkSurface),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("bot_check_confirmed_chip")
            )

            AssistChip(
                onClick = { showNotificationsSheet = true },
                label = { Text("Avisar (${players.size})", color = DarkBackground, fontWeight = FontWeight.Bold) },
                leadingIcon = { Icon(Icons.Default.Send, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(containerColor = WhatsAppGreen),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("bot_notify_players_chip")
            )
        }

        if (botError != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CoralFine.copy(alpha = 0.15f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = botError!!,
                    style = Typography.bodyMedium,
                    color = CoralFine,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.dismissBotError() }) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar erro", tint = CoralFine)
                }
            }
        }

        // Chat Feed
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(DarkSurface.copy(alpha = 0.65f))
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SmartToy,
                        contentDescription = null,
                        tint = WhatsAppGreen,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Assistente WhatsApp da Missa",
                        style = Typography.titleLarge,
                        color = WarmWhite,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Pede-me para inscrever jogadores, colar uma lista do WhatsApp, perguntar se alguém está confirmado para sábado (ex: \"A Ana Silva joga sábado?\") ou enviar atualizações diretas!",
                        style = Typography.bodyMedium,
                        color = SoftGray,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.docId.ifEmpty { "${it.sender}_${it.text.hashCode()}" } }) { msg ->
                        BotMessageBubble(
                            msg = msg,
                            onCopy = { text ->
                                clipboardManager.setText(AnnotatedString(text))
                                Toast.makeText(context, "Mensagem copiada!", Toast.LENGTH_SHORT).show()
                            },
                            onSendWhatsApp = { text ->
                                WhatsAppLauncher.shareListToWhatsApp(context, text)
                            }
                        )
                    }
                    if (isThinking) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = WhatsAppGreen,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Bot a processar lista e confirmações...",
                                    style = Typography.bodyMedium,
                                    color = SoftGray
                                )
                            }
                        }
                    }
                }
            }
        }

        // Input Composer
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ex: Inscreve Carlos (M) ou O Ivan joga sábado?", color = SoftGray) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("bot_prompt_input"),
                maxLines = 3,
                colors = TextFieldDefaults.colors(
                    focusedTextColor = WarmWhite,
                    unfocusedTextColor = WarmWhite,
                    focusedContainerColor = DarkSurface,
                    unfocusedContainerColor = DarkSurface,
                    focusedIndicatorColor = WhatsAppGreen,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                shape = RoundedCornerShape(12.dp)
            )

            IconButton(
                onClick = {
                    if (inputText.isNotBlank() && !isThinking) {
                        val prompt = inputText
                        inputText = ""
                        viewModel.sendBotPrompt(prompt)
                    }
                },
                enabled = !isThinking && inputText.isNotBlank(),
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (inputText.isNotBlank() && !isThinking) WhatsAppGreen else DarkCardSurface)
                    .testTag("bot_send_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Enviar mensagem",
                    tint = if (inputText.isNotBlank() && !isThinking) DarkBackground else SoftGray
                )
            }
        }
    }

    // Paste WhatsApp List Dialog
    if (showPasteListDialog) {
        var pastedText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteListDialog = false },
            title = {
                Text("Colar Lista do WhatsApp", style = Typography.titleLarge, color = PadelLime)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Cola aqui nomes ou mensagens do grupo WhatsApp. O Bot vai identificar automaticamente os nomes, categorias (M/F) e telefones e adicioná-los às inscrições.",
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )
                    TextField(
                        value = pastedText,
                        onValueChange = { pastedText = it },
                        placeholder = { Text("1. Ivan Silva 923200001\n2. Ana Costa (F)", color = SoftGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        colors = TextFieldDefaults.colors(
                            focusedTextColor = WarmWhite,
                            unfocusedTextColor = WarmWhite,
                            focusedContainerColor = DarkCardSurface,
                            unfocusedContainerColor = DarkCardSurface,
                            focusedIndicatorColor = WhatsAppGreen,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pastedText.isNotBlank()) {
                            viewModel.sendBotPrompt(
                                "Extrai e inscreve na lista de sábado todos estes jogadores da mensagem do WhatsApp:\n$pastedText"
                            )
                            showPasteListDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = DarkBackground)
                ) {
                    Text("Processar Lista", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteListDialog = false }) {
                    Text("Cancelar", color = SoftGray)
                }
            },
            containerColor = DarkSurface
        )
    }

    // Direct Player Confirmation & WhatsApp Dispatch Dialog
    if (showNotificationsSheet) {
        AlertDialog(
            onDismissRequest = { showNotificationsSheet = false },
            title = {
                Column {
                    Text("Notificações WhatsApp 🎾", style = Typography.titleLarge, color = WhatsAppGreen, fontWeight = FontWeight.Bold)
                    Text(saturdayDate, style = Typography.bodySmall, color = SoftGray)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val fullListMsg = WhatsAppLauncher.buildFullInscriptionsWhatsAppList(players, saturdayDate)
                            WhatsAppLauncher.shareListToWhatsApp(context, fullListMsg)
                            viewModel.markPlayersNotified(players.take(32).map { it.docId })
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = DarkBackground),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enviar Lista Geral no Grupo WA", fontWeight = FontWeight.Bold)
                    }

                    HorizontalDivider(color = DarkCardSurface)

                    if (players.isEmpty()) {
                        Text("Sem jogadores inscritos ainda.", style = Typography.bodyMedium, color = SoftGray)
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(players, key = { _, p -> p.docId }) { idx, player ->
                                val isConfirmed = idx < 32
                                val assignedCourt = courtMap[player.docId]
                                val partnerName = player.fixedPartnerName
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(DarkCardSurface)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = player.name,
                                            style = Typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                            color = WarmWhite
                                        )
                                        val statusLabel = if (isConfirmed) {
                                            val courtStr = assignedCourt?.let { " • Campo $it" } ?: ""
                                            "✅ Confirmado #${idx + 1}$courtStr"
                                        } else {
                                            "⏳ Reserva R${idx - 31}"
                                        }
                                        Text(
                                            text = statusLabel,
                                            style = Typography.bodySmall,
                                            color = if (isConfirmed) PadelLime else AlertGold
                                        )
                                        if (player.confirmedNotified) {
                                            Text(
                                                text = "✓ Atualização enviada",
                                                style = Typography.labelSmall,
                                                color = ElectricTeal
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = {
                                            val msg = WhatsAppLauncher.buildPlayerStatusMessage(
                                                player = player,
                                                indexInList = idx,
                                                assignedCourtNumber = assignedCourt,
                                                partnerName = partnerName,
                                                saturdayDate = saturdayDate
                                            )
                                            WhatsAppLauncher.sendDirectWhatsAppMessage(
                                                context = context,
                                                phone = player.whatsappPhone,
                                                message = msg
                                            )
                                            viewModel.markPlayersNotified(listOf(player.docId))
                                        }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(WhatsAppGreen.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Send,
                                                contentDescription = "Enviar atualização WhatsApp",
                                                tint = WhatsAppGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsSheet = false }) {
                    Text("Fechar", color = PadelLime)
                }
            },
            containerColor = DarkSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun BotMessageBubble(
    msg: BotChatMessage,
    onCopy: (String) -> Unit,
    onSendWhatsApp: (String) -> Unit
) {
    val isUser = msg.sender == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .background(if (isUser) PadelLime.copy(alpha = 0.18f) else DarkCardSurface)
                .border(
                    width = 1.dp,
                    color = if (isUser) PadelLime.copy(alpha = 0.4f) else WhatsAppGreen.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!msg.actionSummary.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(ElectricTeal.copy(alpha = 0.16f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "⚡ ${msg.actionSummary}",
                            style = Typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ElectricTeal
                        )
                    }
                }

                Text(
                    text = msg.text,
                    style = Typography.bodyLarge,
                    color = WarmWhite
                )

                if (!msg.whatsappBroadcastText.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkBackground)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "MENSAGEM WHATSAPP PRONTA:",
                            style = Typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = WhatsAppGreen
                        )
                        Text(
                            text = msg.whatsappBroadcastText,
                            style = Typography.bodyMedium,
                            color = WarmWhite
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onCopy(msg.whatsappBroadcastText) },
                                border = androidx.compose.foundation.BorderStroke(1.dp, SoftGray.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = WarmWhite, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Copiar", color = WarmWhite, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { onSendWhatsApp(msg.whatsappBroadcastText) },
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = DarkBackground),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("WhatsApp", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
