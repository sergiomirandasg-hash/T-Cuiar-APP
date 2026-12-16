package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AthleteProfile
import com.example.data.Player
import com.example.ui.theme.*
import com.example.ui.viewmodel.PadelViewModel
import java.util.Calendar
import java.util.concurrent.TimeUnit

@Composable
fun DashboardTab(
    players: List<Player>,
    athleteProfile: AthleteProfile?,
    viewModel: PadelViewModel,
    isOpen: Boolean,
    isAdminMode: Boolean,
    hasCompletedDraw: Boolean,
    onGoToRegister: () -> Unit,
    onGoToDuplas: () -> Unit,
    onGoToProfile: () -> Unit,
    onGoToBot: () -> Unit,
    onGoToRules: () -> Unit
) {
    var countdownText by remember { mutableStateOf(getCountdownString()) }
    val nextSaturdayStr = remember { getNextSaturdayDate() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        while (true) {
            countdownText = getCountdownString()
            kotlinx.coroutines.delay(60_000)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Profile completion / Quick self-inscribe / User Mode banner
        item {
            if (athleteProfile == null) {
                if (isAdminMode) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ElectricTeal.copy(alpha = 0.12f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricTeal.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .clickable { onGoToProfile() }
                            .testTag("complete_profile_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = "Completar Registo",
                                tint = ElectricTeal,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Completa o teu Registo de Atleta",
                                    style = Typography.titleLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                    color = ElectricTeal
                                )
                                Text(
                                    text = "Guarda o teu nome, WhatsApp e categoria para te inscreveres com 1 toque.",
                                    style = Typography.bodyMedium,
                                    color = WarmWhite
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ArrowForward,
                                contentDescription = null,
                                tint = ElectricTeal
                            )
                        }
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ElectricTeal.copy(alpha = 0.12f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricTeal.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .testTag("user_mode_welcome_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SportsTennis,
                                contentDescription = "Modo Utilizador",
                                tint = ElectricTeal,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Bem-vindo à Missa de Sábado",
                                    style = Typography.titleLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                    color = ElectricTeal
                                )
                                Text(
                                    text = if (hasCompletedDraw) {
                                        "Sorteio concluído! Já podes consultar as duplas e campos."
                                    } else {
                                        "Inscreve-te na aba Inscrições. As duplas aparecem após o sorteio."
                                    },
                                    style = Typography.bodyMedium,
                                    color = WarmWhite
                                )
                            }
                        }
                    }
                }
            } else {
                val alreadyInscribed = players.any { it.name.equals(athleteProfile.fullName, ignoreCase = true) }
                val myIndex = players.indexOfFirst { it.name.equals(athleteProfile.fullName, ignoreCase = true) }
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ATLETA REGISTADO",
                                style = Typography.labelMedium,
                                color = ElectricTeal
                            )
                            Text(
                                text = "${athleteProfile.fullName} (${athleteProfile.category})",
                                style = Typography.titleLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = WarmWhite
                            )
                            val statusText = when {
                                myIndex in 0 until 32 -> "✅ Confirmado na vaga #${myIndex + 1}/32 para Sábado"
                                myIndex >= 32 -> "⏳ Reserva R${myIndex - 31} para Sábado"
                                else -> "📱 WhatsApp: ${athleteProfile.whatsappPhone}"
                            }
                            Text(
                                text = statusText,
                                style = Typography.bodyMedium,
                                color = if (myIndex in 0 until 32) PadelLime else SoftGray
                            )
                        }
                        if (!alreadyInscribed && isOpen) {
                            Button(
                                onClick = {
                                    viewModel.enrollSelfFromProfile(
                                        onSuccess = {
                                            Toast.makeText(context, "${athleteProfile.fullName} inscrito!", Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PadelLime,
                                    contentColor = DarkBackground
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_self_enroll_btn")
                            ) {
                                Text("Inscrever-me", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Next Match Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "PRÓXIMO ENCONTRO",
                        style = Typography.labelMedium,
                        color = ElectricTeal
                    )
                    Text(
                        text = nextSaturdayStr,
                        style = Typography.displayLarge.copy(fontSize = 24.sp),
                        color = WarmWhite
                    )
                    Text(
                        text = "Início: 10:30 (Concentração 10:15)",
                        style = Typography.bodyLarge,
                        color = SoftGray
                    )
                }
            }
        }

        // Live Countdown Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkCardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "CONTAGEM DECRESCENTE",
                        style = Typography.labelMedium,
                        color = PadelLime,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = countdownText,
                        style = Typography.displayLarge.copy(
                            fontSize = 32.sp,
                            fontFamily = FontFamily.Monospace
                        ),
                        color = WarmWhite,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    Text(
                        text = "Jogos disputados todos os Sábados",
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )
                }
            }
        }

        // Open/Closed Status
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isOpen) PadelLime.copy(alpha = 0.15f) else CoralFine.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isOpen) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isOpen) PadelLime else CoralFine
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isOpen) "Inscrições Prontas! ✅" else "Inscrições Fechadas! 🔑",
                            style = Typography.titleLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            color = if (isOpen) PadelLime else CoralFine
                        )
                        Text(
                            text = if (isOpen) "Podes registar o teu nome para a missa." else "Inscrições abrem às Quintas-feiras às 15:00.",
                            style = Typography.bodyMedium,
                            color = SoftGray
                        )
                    }
                }
            }
        }

        // Inscription stats card
        item {
            val confirmedCount = players.take(32).size
            val reserveCount = (players.size - 32).coerceAtLeast(0)
            val vacantSlots = 32 - confirmedCount

            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "ESTADO DAS INSCRIÇÕES",
                        style = Typography.labelMedium,
                        color = ElectricTeal
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "$confirmedCount / 32",
                                style = Typography.displayLarge.copy(fontSize = 28.sp),
                                color = PadelLime
                            )
                            Text("Confirmados", style = Typography.bodyMedium, color = SoftGray)
                        }
                        if (reserveCount > 0) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "+$reserveCount",
                                    style = Typography.displayLarge.copy(fontSize = 28.sp),
                                    color = AlertGold
                                )
                                Text("Na Fila de Espera", style = Typography.bodyMedium, color = SoftGray)
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "$vacantSlots",
                                    style = Typography.displayLarge.copy(fontSize = 28.sp),
                                    color = SoftGray
                                )
                                Text("Vagas Restantes", style = Typography.bodyMedium, color = SoftGray)
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { confirmedCount / 32f },
                        color = PadelLime,
                        trackColor = DarkCardSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onGoToRegister,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isOpen) PadelLime else DarkCardSurface,
                                contentColor = if (isOpen) DarkBackground else SoftGray
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dash_register_btn")
                        ) {
                            Text(
                                text = if (isOpen) "Inscrições" else "Ver Lista",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (isAdminMode) {
                            Button(
                                onClick = onGoToBot,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF25D366),
                                    contentColor = DarkBackground
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dash_open_bot_btn")
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bot WA", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = onGoToDuplas,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (hasCompletedDraw) ElectricTeal else DarkCardSurface,
                                    contentColor = if (hasCompletedDraw) DarkBackground else SoftGray
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dash_open_duplas_btn")
                            ) {
                                Icon(
                                    imageVector = if (hasCompletedDraw) Icons.Default.Groups else Icons.Default.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasCompletedDraw) "Ver Duplas" else "Sorteio",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Rules Info teaser (Admin Mode only since Clube -> Regras is admin-accessible)
        if (isAdminMode) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onGoToRules() }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("REGULAMENTO & MULTAS", style = Typography.labelMedium, color = CoralFine)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Atrasos e cancelamentos tardios estão sujeitos a penalizações. Lê as regras.",
                                style = Typography.bodyMedium,
                                color = SoftGray
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Ver Regras",
                            tint = PadelLime,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InscriptionsTab(
    players: List<Player>,
    athleteProfile: AthleteProfile?,
    viewModel: PadelViewModel,
    isOpen: Boolean,
    isAdminMode: Boolean,
    onRemovePlayerTriggered: (Player) -> Unit
) {
    var playerName by remember { mutableStateOf("") }
    var playerPhone by remember { mutableStateOf("") }
    var playerCategory by remember { mutableStateOf("Masculino") }
    val context = LocalContext.current
    var pairingPlayer by remember { mutableStateOf<Player?>(null) }

    val isQueueFull = players.size >= 32

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "NOVA INSCRIÇÃO",
                            style = Typography.labelMedium,
                            color = PadelLime
                        )
                        if (isOpen && athleteProfile != null) {
                            TextButton(
                                onClick = {
                                    viewModel.enrollSelfFromProfile(
                                        onSuccess = {
                                            Toast.makeText(context, "${athleteProfile.fullName} inscrito!", Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("inscribe_self_profile_btn")
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = ElectricTeal, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Usar o meu Registo", color = ElectricTeal, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (isOpen) {
                        TextField(
                            value = playerName,
                            onValueChange = { playerName = it },
                            placeholder = { Text("Nome Completo do Jogador", color = SoftGray) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_name_input"),
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = WarmWhite,
                                unfocusedTextColor = WarmWhite,
                                focusedContainerColor = DarkCardSurface,
                                unfocusedContainerColor = DarkCardSurface,
                                focusedIndicatorColor = PadelLime,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            shape = RoundedCornerShape(8.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextField(
                                value = playerPhone,
                                onValueChange = { playerPhone = it },
                                placeholder = { Text("WhatsApp (opcional, ex: 923...)", color = SoftGray) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_phone_input"),
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedTextColor = WarmWhite,
                                    unfocusedTextColor = WarmWhite,
                                    focusedContainerColor = DarkCardSurface,
                                    unfocusedContainerColor = DarkCardSurface,
                                    focusedIndicatorColor = PadelLime,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                shape = RoundedCornerShape(8.dp)
                            )

                            Button(
                                onClick = {
                                    val submittedName = playerName.trim().replace(Regex("\\s+"), " ")
                                    val submittedCategory = playerCategory
                                    viewModel.addPlayer(
                                        name = submittedName,
                                        category = submittedCategory,
                                        whatsappPhone = playerPhone.ifBlank { null },
                                        onSuccess = {
                                            Toast.makeText(context, "$submittedName inscrito em $submittedCategory!", Toast.LENGTH_SHORT).show()
                                            playerName = ""
                                            playerPhone = ""
                                        },
                                        onError = { error ->
                                            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isQueueFull) AlertGold else PadelLime,
                                    contentColor = DarkBackground
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("inscribe_submit_btn")
                            ) {
                                Text(
                                    text = if (isQueueFull) "+ Reserva" else "Inscrever",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Categoria:",
                                style = Typography.bodyMedium,
                                color = SoftGray,
                                fontWeight = FontWeight.Bold
                            )
                            listOf("Masculino", "Feminino").forEach { cat ->
                                val isSelected = playerCategory == cat
                                val catColor = if (cat == "Feminino") CategoryPink else CategoryBlue
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { playerCategory = cat },
                                    label = {
                                        Text(
                                            text = if (cat == "Masculino") "Masculino ♂" else "Feminino ♀",
                                            style = Typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) DarkBackground else catColor
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = catColor,
                                        containerColor = DarkCardSurface
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = if (isSelected) catColor else catColor.copy(alpha = 0.45f),
                                        selectedBorderColor = catColor,
                                        borderWidth = 1.dp,
                                        selectedBorderWidth = 1.dp
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("category_chip_${cat.lowercase()}")
                                )
                            }
                        }

                        val enrollmentDestText = if (isQueueFull) {
                            "Nota: Lotação de 32 atingida. Esta inscrição entrará na lista de RESERVAS."
                        } else {
                            "Disponível: Inscrição entra na LISTA PRINCIPAL (Vaga #${players.size + 1}/32)."
                        }
                        Text(
                            text = enrollmentDestText,
                            style = Typography.bodyMedium,
                            color = if (isQueueFull) AlertGold else ElectricTeal,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CoralFine.copy(alpha = 0.12f))
                                .padding(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = CoralFine, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "INSCRIÇÕES FECHADAS temporariamente",
                                        style = Typography.titleLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                        color = CoralFine
                                    )
                                }
                                Text(
                                    text = "As inscrições abrem automaticamente todas as quintas-feiras a partir das 15h00.",
                                    style = Typography.bodyMedium,
                                    color = WarmWhite
                                )
                                Text(
                                    text = "Próxima Abertura: ${viewModel.getNextOpeningDateTime()}",
                                    style = Typography.labelMedium,
                                    color = PadelLime,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "LISTA DE JOGADORES (Total: ${players.size})",
                style = Typography.labelMedium,
                color = SoftGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
            )
        }

        if (players.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkSurface)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.List, contentDescription = null, tint = SoftGray, modifier = Modifier.size(48.dp))
                        Text("Lista Inicial Vazia", style = Typography.titleLarge, color = WarmWhite)
                        Text(
                            text = if (isAdminMode) {
                                "Introduz o teu nome acima, usa o Bot WhatsApp para colar uma lista, ou simula 35 jogadores nas definições."
                            } else {
                                "Introduz o teu nome acima para garantir a tua vaga na Missa de Sábado."
                            },
                            style = Typography.bodyMedium,
                            color = SoftGray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            val confirmedPlayers = players.take(32)
            val reservePlayers = if (players.size > 32) players.drop(32) else emptyList()

            item {
                Text(
                    text = "LISTA PRINCIPAL (MÁX 32)",
                    style = Typography.labelMedium,
                    color = PadelLime,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

                itemsIndexed(confirmedPlayers, key = { _, p -> p.docId }) { idx, player ->
                    val partnerName = player.fixedPartnerId?.let { partnerId ->
                        players.find { it.docId == partnerId }?.name
                    } ?: player.fixedPartnerName
                    PlayerRowItem(
                        numberDisplay = "${idx + 1}",
                        player = player,
                        isReserve = false,
                        partnerName = partnerName,
                        showAdminActions = isAdminMode,
                        onCancelClick = { onRemovePlayerTriggered(player) },
                        onPairClick = { pairingPlayer = player },
                        onUnpairClick = {
                            viewModel.unlinkFixedPartner(
                                player = player,
                                onSuccess = {
                                    Toast.makeText(context, "Dupla separada com sucesso!", Toast.LENGTH_SHORT).show()
                                }
                            )
                        },
                        modifier = Modifier.testTag("confirmed_item_$idx")
                    )
                }

                if (reservePlayers.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "FILA DE SUPLENTES / RESERVAS",
                            style = Typography.labelMedium,
                            color = AlertGold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    itemsIndexed(reservePlayers, key = { _, p -> p.docId }) { idx, player ->
                        val partnerName = player.fixedPartnerId?.let { partnerId ->
                            players.find { it.docId == partnerId }?.name
                        } ?: player.fixedPartnerName
                        PlayerRowItem(
                            numberDisplay = "R${idx + 1}",
                            player = player,
                            isReserve = true,
                            partnerName = partnerName,
                            showAdminActions = isAdminMode,
                            onCancelClick = { onRemovePlayerTriggered(player) },
                            onPairClick = { pairingPlayer = player },
                            onUnpairClick = {
                                viewModel.unlinkFixedPartner(
                                    player = player,
                                    onSuccess = {
                                        Toast.makeText(context, "Dupla separada com sucesso!", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            },
                            modifier = Modifier.testTag("reserve_item_$idx")
                        )
                    }
                }
            }
        }

    if (isAdminMode && pairingPlayer != null) {
        PreFixPartnerDialog(
            anchorPlayer = pairingPlayer!!,
            allPlayers = players,
            onDismiss = { pairingPlayer = null },
            onSelectPartner = { partner ->
                val p1 = pairingPlayer!!
                viewModel.linkFixedPartner(
                    player1 = p1,
                    player2 = partner,
                    onSuccess = {
                        Toast.makeText(context, "${p1.name} e ${partner.name} pré-fixados!", Toast.LENGTH_SHORT).show()
                    },
                    onError = { err ->
                        Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                    }
                )
                pairingPlayer = null
            }
        )
    }
}

@Composable
fun PreFixPartnerDialog(
    anchorPlayer: Player,
    allPlayers: List<Player>,
    onDismiss: () -> Unit,
    onSelectPartner: (Player) -> Unit
) {
    val candidates = allPlayers.filter {
        it.fixedPartnerId == null && it.docId != anchorPlayer.docId
    }
    val reserveIds = remember(allPlayers) {
        allPlayers.drop(32).map { it.docId }.toSet()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Pré-Fixar Dupla 🔒",
                style = Typography.titleLarge,
                color = PadelLime,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Escolhe o parceiro para ${anchorPlayer.name} (${anchorPlayer.category}) ficar garantido antes do sorteio (Masculino, Feminino ou Misto):",
                    style = Typography.bodyMedium,
                    color = WarmWhite
                )

                if (candidates.isEmpty()) {
                    Text(
                        text = "Não há outros jogadores livres sem dupla no momento.",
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
                        itemsIndexed(candidates, key = { _, c -> c.docId }) { _, candidate ->
                            val pairKind = when {
                                candidate.category != anchorPlayer.category -> "Dupla Mista"
                                candidate.category == "Feminino" -> "Dupla Feminina"
                                else -> "Dupla Masculina"
                            }
                            val isCandidateReserve = candidate.docId in reserveIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(DarkCardSurface)
                                    .clickable { onSelectPartner(candidate) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = candidate.name,
                                        style = Typography.bodyLarge,
                                        color = WarmWhite,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            append("${candidate.category} • $pairKind")
                                            if (isCandidateReserve) append(" • Reserva")
                                        },
                                        style = Typography.bodySmall,
                                        color = if (isCandidateReserve) AlertGold else ElectricTeal
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = "Associar",
                                    tint = PadelLime,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = SoftGray)
            }
        },
        containerColor = DarkSurface,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
fun PlayerRowItem(
    numberDisplay: String,
    player: Player,
    isReserve: Boolean,
    partnerName: String?,
    showAdminActions: Boolean = true,
    onCancelClick: () -> Unit,
    onPairClick: () -> Unit,
    onUnpairClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isReserve) AlertGold.copy(alpha = 0.2f) else PadelLime.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = numberDisplay,
                        style = Typography.labelMedium,
                        color = if (isReserve) AlertGold else PadelLime,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = player.name,
                        style = Typography.bodyLarge,
                        color = WarmWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (player.category == "Feminino") "Feminino ♀" else "Masculino ♂",
                            style = Typography.bodySmall,
                            color = if (player.category == "Feminino") CategoryPink else CategoryBlue,
                            fontWeight = FontWeight.Bold
                        )
                        if (partnerName != null) {
                            Text("•", style = Typography.bodySmall, color = SoftGray)
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = ElectricTeal,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Fixa c/ $partnerName",
                                style = Typography.bodySmall,
                                color = ElectricTeal,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (showAdminActions) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (player.fixedPartnerId != null) {
                        IconButton(onClick = onUnpairClick) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(DarkCardSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LinkOff,
                                    contentDescription = "Separar dupla",
                                    modifier = Modifier.size(16.dp),
                                    tint = AlertGold
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = onPairClick) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(DarkCardSurface),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = "Pré-fixar dupla",
                                    modifier = Modifier.size(16.dp),
                                    tint = PadelLime
                                )
                            }
                        }
                    }

                    IconButton(onClick = onCancelClick) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(DarkCardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancelar inscrição",
                                modifier = Modifier.size(16.dp),
                                tint = CoralFine
                            )
                        }
                    }
                }
            }
        }
    }
}

fun getNextSaturdayDate(): String {
    val cal = Calendar.getInstance()
    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val daysToSaturday = (Calendar.SATURDAY - dayOfWeek + 7) % 7
    val correctedDays = if (daysToSaturday == 0 && (cal.get(Calendar.HOUR_OF_DAY) > 10 || (cal.get(Calendar.HOUR_OF_DAY) == 10 && cal.get(Calendar.MINUTE) >= 30))) {
        7
    } else {
        daysToSaturday
    }
    cal.add(Calendar.DAY_OF_MONTH, correctedDays)
    val monthNames = arrayOf("Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro")
    return "Sábado, ${cal.get(Calendar.DAY_OF_MONTH)} de ${monthNames[cal.get(Calendar.MONTH)]}"
}

fun getCountdownString(): String {
    val current = Calendar.getInstance()
    val target = Calendar.getInstance()
    val daysToSaturday = (Calendar.SATURDAY - current.get(Calendar.DAY_OF_WEEK) + 7) % 7
    val correctedDays = if (daysToSaturday == 0 && (current.get(Calendar.HOUR_OF_DAY) > 10 || (current.get(Calendar.HOUR_OF_DAY) == 10 && current.get(Calendar.MINUTE) >= 30))) {
        7
    } else {
        daysToSaturday
    }
    target.add(Calendar.DAY_OF_MONTH, correctedDays)
    target.set(Calendar.HOUR_OF_DAY, 10)
    target.set(Calendar.MINUTE, 30)
    target.set(Calendar.SECOND, 0)
    target.set(Calendar.MILLISECOND, 0)

    val diffMs = target.timeInMillis - current.timeInMillis
    if (diffMs <= 0) return "MISSA EM ANDAMENTO! 🎾"

    val days = TimeUnit.MILLISECONDS.toDays(diffMs)
    val hours = TimeUnit.MILLISECONDS.toHours(diffMs) % 24
    val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMs) % 60
    return if (days > 0) "${days}d ${hours}h ${minutes}m" else "${hours}h ${minutes}m"
}
