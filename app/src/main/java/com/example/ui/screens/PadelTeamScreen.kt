package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Player
import com.example.data.UiState
import com.example.ui.theme.*
import com.example.ui.viewmodel.PadelViewModel

enum class TabScreen(val label: String, val icon: ImageVector) {
    DASHBOARD("Missa", Icons.Default.Home),
    LISTA("Inscrições", Icons.Default.List),
    DUPLAS("Duplas", Icons.Default.Groups),
    BOT("Bot WA", Icons.Default.Chat),
    CLUBE("Clube", Icons.Default.Person)
}

@Composable
fun PadelTeamScreen(
    viewModel: PadelViewModel,
    userEmail: String?,
    userDisplayName: String?,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playersState by viewModel.playersState.collectAsStateWithLifecycle()
    val winnersState by viewModel.winnersState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val players by viewModel.allPlayers.collectAsStateWithLifecycle()
    val winners by viewModel.allWinners.collectAsStateWithLifecycle()
    val athleteProfile by viewModel.athleteProfile.collectAsStateWithLifecycle()
    val isBypassed by viewModel.isScheduleBypassed.collectAsStateWithLifecycle()
    val isAdminMode by viewModel.isAdminMode.collectAsStateWithLifecycle()
    val hasCompletedDraw by viewModel.hasCompletedDraw.collectAsStateWithLifecycle()
    val isOpen = viewModel.areInscriptionsOpen() || isBypassed

    var currentTabName by rememberSaveable { mutableStateOf(TabScreen.DASHBOARD.name) }
    val currentTab = remember(currentTabName) { TabScreen.valueOf(currentTabName) }
    var clubSubTabName by rememberSaveable { mutableStateOf(ClubSubTab.PROFILE.name) }
    val clubSubTab = remember(clubSubTabName) { ClubSubTab.valueOf(clubSubTabName) }
    val context = LocalContext.current

    var playerToDelete by remember { mutableStateOf<Player?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAdminMenu by remember { mutableStateOf(false) }
    var showRoleModeDialog by remember { mutableStateOf(false) }
    var dismissedErrorMessage by remember { mutableStateOf<String?>(null) }

    val activeFirestoreError = remember(playersState, winnersState, profileState) {
        (playersState as? UiState.Error)?.message
            ?: (winnersState as? UiState.Error)?.message
            ?: (profileState as? UiState.Error)?.message
    }

    LaunchedEffect(activeFirestoreError) {
        if (activeFirestoreError == null) {
            dismissedErrorMessage = null
        }
    }

    LaunchedEffect(isAdminMode) {
        if (!isAdminMode) {
            if (currentTab == TabScreen.BOT || currentTab == TabScreen.CLUBE) {
                currentTabName = TabScreen.DASHBOARD.name
            }
            showAdminMenu = false
            showDeleteConfirm = false
            playerToDelete = null
        }
    }

    val visibleTabs = remember(isAdminMode) {
        if (isAdminMode) {
            TabScreen.values().toList()
        } else {
            listOf(TabScreen.DASHBOARD, TabScreen.LISTA, TabScreen.DUPLAS)
        }
    }

    BackHandler(enabled = currentTab != TabScreen.DASHBOARD) {
        currentTabName = TabScreen.DASHBOARD.name
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar(
                containerColor = DarkSurface,
                tonalElevation = 8.dp,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                visibleTabs.forEach { tab ->
                    val isSelected = currentTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { currentTabName = tab.name },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = if (isSelected) PadelLime else SoftGray
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                style = Typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) PadelLime else SoftGray,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = DarkCardSurface
                        ),
                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .padding(innerPadding)
        ) {
            HeaderView(
                athleteName = athleteProfile?.fullName ?: userDisplayName,
                isAdminMode = isAdminMode,
                onRoleSwitchClick = { showRoleModeDialog = true },
                onProfileClick = {
                    if (isAdminMode) {
                        clubSubTabName = ClubSubTab.PROFILE.name
                        currentTabName = TabScreen.CLUBE.name
                    }
                },
                onAdminClick = {
                    if (isAdminMode) {
                        showAdminMenu = true
                    }
                },
                onSignOut = onSignOut
            )

            if (activeFirestoreError != null && activeFirestoreError != dismissedErrorMessage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CoralFine.copy(alpha = 0.16f))
                        .border(1.dp, CoralFine.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("firestore_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Erro de sincronização",
                            tint = CoralFine,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = activeFirestoreError,
                            style = Typography.bodySmall,
                            color = WarmWhite
                        )
                    }
                    IconButton(onClick = { dismissedErrorMessage = activeFirestoreError }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar aviso",
                            tint = CoralFine
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = {
                        fadeIn(animationSpec = spring()) togetherWith fadeOut(animationSpec = spring())
                    },
                    label = "TabTransition"
                ) { tab ->
                    when (tab) {
                        TabScreen.DASHBOARD -> DashboardTab(
                            players = players,
                            athleteProfile = athleteProfile,
                            viewModel = viewModel,
                            isOpen = isOpen,
                            isAdminMode = isAdminMode,
                            hasCompletedDraw = hasCompletedDraw,
                            onGoToRegister = { currentTabName = TabScreen.LISTA.name },
                            onGoToDuplas = { currentTabName = TabScreen.DUPLAS.name },
                            onGoToProfile = {
                                if (isAdminMode) {
                                    clubSubTabName = ClubSubTab.PROFILE.name
                                    currentTabName = TabScreen.CLUBE.name
                                }
                            },
                            onGoToBot = {
                                if (isAdminMode) {
                                    currentTabName = TabScreen.BOT.name
                                }
                            },
                            onGoToRules = {
                                if (isAdminMode) {
                                    clubSubTabName = ClubSubTab.REGRAS.name
                                    currentTabName = TabScreen.CLUBE.name
                                }
                            }
                        )
                        TabScreen.LISTA -> InscriptionsTab(
                            players = players,
                            athleteProfile = athleteProfile,
                            viewModel = viewModel,
                            isOpen = isOpen,
                            isAdminMode = isAdminMode,
                            onRemovePlayerTriggered = { player ->
                                if (isAdminMode) {
                                    playerToDelete = player
                                    showDeleteConfirm = true
                                }
                            }
                        )
                        TabScreen.DUPLAS -> DuplasTab(
                            players = players,
                            viewModel = viewModel,
                            isAdminMode = isAdminMode,
                            hasCompletedDraw = hasCompletedDraw
                        )
                        TabScreen.BOT -> {
                            if (isAdminMode) {
                                WhatsAppBotTab(
                                    players = players,
                                    viewModel = viewModel
                                )
                            }
                        }
                        TabScreen.CLUBE -> {
                            if (isAdminMode) {
                                ClubTab(
                                    initialSubTab = clubSubTab,
                                    athleteProfile = athleteProfile,
                                    winners = winners,
                                    userEmail = userEmail,
                                    userDisplayName = userDisplayName,
                                    viewModel = viewModel,
                                    onSignOut = onSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isAdminMode && showDeleteConfirm && playerToDelete != null) {
        AlertDialog(
            onDismissRequest = {
                showDeleteConfirm = false
                playerToDelete = null
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = "Alerta de Cancelamento", tint = AlertGold)
                    Text("Cancelar Inscrição?", style = Typography.titleLarge, color = WarmWhite)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Tens a certeza que desejas cancelar a inscrição de ${playerToDelete?.name}?",
                        style = Typography.bodyLarge,
                        color = WarmWhite
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CoralFine.copy(alpha = 0.15f))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("⚠️ LEMBRETE DE MULTA:", style = Typography.bodyMedium, fontWeight = FontWeight.Bold, color = CoralFine)
                            Text("📅 Até 24h antes dos jogos: multa de 4.000 Kz.", style = Typography.bodyMedium, color = WarmWhite)
                            Text("⏱️ Após lançamento da lista / antes do jogo: multa de 14.500 Kz.", style = Typography.bodyMedium, color = WarmWhite)
                            Text("🌙 Depois da 00h00 (campo completo): multa de 28.000 Kz.", style = Typography.bodyMedium, color = WarmWhite)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        playerToDelete?.let {
                            viewModel.removePlayer(it)
                            Toast.makeText(context, "${it.name} removido da lista.", Toast.LENGTH_SHORT).show()
                        }
                        showDeleteConfirm = false
                        playerToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralFine),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Confirmar Remoção", color = WarmWhite)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        playerToDelete = null
                    }
                ) {
                    Text("Manter Inscrito", color = SoftGray)
                }
            },
            containerColor = DarkSurface
        )
    }

    if (isAdminMode && showAdminMenu) {
        AlertDialog(
            onDismissRequest = { showAdminMenu = false },
            title = {
                Text("Funções de Administração", style = Typography.titleLarge, color = PadelLime)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Gerencia as regras de inscrições abertas às Quintas 15:00 ou simula uma lista completa.",
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkCardSurface)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Forçar Abertura", style = Typography.titleLarge.copy(fontSize = 14.sp), color = WarmWhite)
                            Text("Bypass horário (Quintas 15:00)", style = Typography.bodyMedium, color = SoftGray)
                        }
                        Switch(
                            checked = isBypassed,
                            onCheckedChange = { viewModel.isScheduleBypassed.value = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = PadelLime, checkedTrackColor = PadelLime.copy(alpha = 0.5f))
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.loadSamplePlayers()
                            showAdminMenu = false
                            Toast.makeText(context, "Lista de exemplo carregada (35 jogadores)", Toast.LENGTH_LONG).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("load_sample_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricTeal, contentColor = DarkBackground)
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simular 35 Jogadores", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.clearAll()
                                showAdminMenu = false
                                Toast.makeText(context, "Lista de inscritos limpa.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clear_players_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = CoralFine, contentColor = WarmWhite)
                        ) {
                            Text("Limpar Inscritos")
                        }

                        Button(
                            onClick = {
                                viewModel.clearWinners()
                                showAdminMenu = false
                                Toast.makeText(context, "Hall of Fame redefinido.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CoralFine.copy(alpha = 0.5f), contentColor = WarmWhite)
                        ) {
                            Text("Limpar Fama")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showAdminMenu = false
                            onSignOut()
                        },
                        border = androidx.compose.foundation.BorderStroke(1.dp, SoftGray.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null, tint = SoftGray, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Terminar Sessão", color = WarmWhite)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdminMenu = false }) {
                    Text("Fechar", color = PadelLime)
                }
            },
            containerColor = DarkSurface
        )
    }

    if (showRoleModeDialog) {
        AlertDialog(
            onDismissRequest = { showRoleModeDialog = false },
            title = {
                Text(
                    text = "Modo de Acesso",
                    style = Typography.titleLarge,
                    color = WarmWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Alterna entre a visão completa de Administrador e a visão simplificada de Utilizador:",
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isAdminMode) PadelLime.copy(alpha = 0.14f) else DarkCardSurface)
                            .border(
                                width = 1.dp,
                                color = if (isAdminMode) PadelLime else SoftGray.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                viewModel.setAdminMode(true)
                                showRoleModeDialog = false
                                Toast.makeText(context, "Modo Administrador ativado 🛡️", Toast.LENGTH_SHORT).show()
                            }
                            .padding(12.dp)
                            .testTag("select_admin_mode_option"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Administrador",
                            tint = PadelLime
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo Administrador",
                                style = Typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = PadelLime
                            )
                            Text(
                                text = "Acesso total: inscrições, pré-fixar duplas, sortear duplas e campos, Bot WA e Clube.",
                                style = Typography.bodySmall,
                                color = WarmWhite
                            )
                        }
                        if (isAdminMode) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Ativo", tint = PadelLime)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!isAdminMode) ElectricTeal.copy(alpha = 0.14f) else DarkCardSurface)
                            .border(
                                width = 1.dp,
                                color = if (!isAdminMode) ElectricTeal else SoftGray.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                viewModel.setAdminMode(false)
                                showRoleModeDialog = false
                                Toast.makeText(context, "Modo Utilizador ativado 👤", Toast.LENGTH_SHORT).show()
                            }
                            .padding(12.dp)
                            .testTag("select_user_mode_option"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Utilizador",
                            tint = ElectricTeal
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modo Utilizador",
                                style = Typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ElectricTeal
                            )
                            Text(
                                text = "Apenas permite inscrever-se e consultar as duplas após o sorteio.",
                                style = Typography.bodySmall,
                                color = WarmWhite
                            )
                        }
                        if (!isAdminMode) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Ativo", tint = ElectricTeal)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRoleModeDialog = false }) {
                    Text("Fechar", color = SoftGray)
                }
            },
            containerColor = DarkSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
fun HeaderView(
    athleteName: String?,
    isAdminMode: Boolean,
    onRoleSwitchClick: () -> Unit,
    onProfileClick: () -> Unit,
    onAdminClick: () -> Unit,
    onSignOut: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val strokeWidth = 1.dp.toPx()
                val y = size.height - strokeWidth / 2
                drawLine(
                    color = PadelLime.copy(alpha = 0.3f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeWidth
                )
            }
            .background(
                Brush.verticalGradient(
                    colors = listOf(DarkSurface, DarkBackground)
                )
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.img_logo,
                        contentDescription = "Tá Cuiar Padel Team Logo",
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Fit
                    )
                    Column {
                        Text(
                            text = "TÁ CUIAR",
                            style = Typography.titleLarge.copy(
                                letterSpacing = 1.sp,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black
                            ),
                            color = WarmWhite,
                            maxLines = 1
                        )
                        Text(
                            text = "PADEL TEAM",
                            style = Typography.labelMedium.copy(
                                letterSpacing = 2.sp,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = PadelLime,
                            maxLines = 1
                        )
                    }
                }
                if (!athleteName.isNullOrBlank()) {
                    Text(
                        text = "Missa de Sábado 🎾 • $athleteName",
                        style = Typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = SoftGray,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isAdminMode) PadelLime.copy(alpha = 0.16f) else ElectricTeal.copy(alpha = 0.16f))
                        .border(
                            width = 1.dp,
                            color = if (isAdminMode) PadelLime.copy(alpha = 0.6f) else ElectricTeal.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable { onRoleSwitchClick() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("role_mode_pill"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isAdminMode) Icons.Default.AdminPanelSettings else Icons.Default.Person,
                            contentDescription = "Alternar modo de acesso",
                            tint = if (isAdminMode) PadelLime else ElectricTeal,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isAdminMode) "ADMIN" else "UTILIZADOR",
                            style = Typography.labelSmall.copy(fontWeight = FontWeight.Black, fontSize = 10.sp),
                            color = if (isAdminMode) PadelLime else ElectricTeal
                        )
                    }
                }

                if (isAdminMode) {
                    IconButton(onClick = onProfileClick) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DarkCardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Perfil de Atleta",
                                tint = ElectricTeal
                            )
                        }
                    }

                    IconButton(onClick = onAdminClick) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DarkCardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Definições Admin",
                                tint = PadelLime
                            )
                        }
                    }
                } else {
                    IconButton(onClick = onSignOut) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DarkCardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Logout,
                                contentDescription = "Terminar Sessão",
                                tint = SoftGray
                            )
                        }
                    }
                }
            }
        }
    }
}
