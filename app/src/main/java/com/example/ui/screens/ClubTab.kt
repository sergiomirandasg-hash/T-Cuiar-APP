package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AthleteProfile
import com.example.data.Winner
import com.example.ui.theme.*
import com.example.ui.viewmodel.PadelViewModel

enum class ClubSubTab(val label: String) {
    PROFILE("Registo"),
    FAME("Fama"),
    REGRAS("Regras"),
    PAGAMENTO("Pagar")
}

@Composable
fun ClubTab(
    initialSubTab: ClubSubTab,
    athleteProfile: AthleteProfile?,
    winners: List<Winner>,
    userEmail: String?,
    userDisplayName: String?,
    viewModel: PadelViewModel,
    onSignOut: () -> Unit
) {
    var subTabName by rememberSaveable(initialSubTab) { mutableStateOf(initialSubTab.name) }
    val subTab = remember(subTabName) { ClubSubTab.valueOf(subTabName) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = subTab.ordinal,
            containerColor = DarkSurface,
            contentColor = PadelLime
        ) {
            ClubSubTab.values().forEach { item ->
                val selected = subTab == item
                Tab(
                    selected = selected,
                    onClick = { subTabName = item.name },
                    text = {
                        Text(
                            text = item.label,
                            style = Typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) PadelLime else SoftGray,
                            maxLines = 1
                        )
                    }
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (subTab) {
                ClubSubTab.PROFILE -> ProfileRegistrationTab(
                    athleteProfile = athleteProfile,
                    userEmail = userEmail,
                    userDisplayName = userDisplayName,
                    viewModel = viewModel,
                    onSignOut = onSignOut
                )
                ClubSubTab.FAME -> FameTab(winners = winners, viewModel = viewModel)
                ClubSubTab.REGRAS -> RulesTab()
                ClubSubTab.PAGAMENTO -> PaymentsTab()
            }
        }
    }
}

@Composable
fun ProfileRegistrationTab(
    athleteProfile: AthleteProfile?,
    userEmail: String?,
    userDisplayName: String?,
    viewModel: PadelViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current

    val isPhoneDisplay = userDisplayName?.startsWith("+") == true
    var fullName by remember(athleteProfile) {
        mutableStateOf(athleteProfile?.fullName ?: if (isPhoneDisplay) "" else userDisplayName.orEmpty())
    }
    var email by remember(athleteProfile) {
        mutableStateOf(athleteProfile?.email ?: userEmail.orEmpty())
    }
    var whatsappPhone by remember(athleteProfile) {
        mutableStateOf(athleteProfile?.whatsappPhone ?: if (isPhoneDisplay) userDisplayName.orEmpty() else "")
    }
    var category by remember(athleteProfile) {
        mutableStateOf(athleteProfile?.category ?: "Masculino")
    }
    var isSaving by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "REGISTO SIMPLIFICADO",
                style = Typography.headlineMedium.copy(fontSize = 20.sp),
                color = PadelLime
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Apenas nome completo, e-mail e WhatsApp para te inscreveres com 1 toque.",
                style = Typography.bodyMedium,
                color = SoftGray
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!userEmail.isNullOrBlank() || (isPhoneDisplay && !userDisplayName.isNullOrBlank())) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = ElectricTeal, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (!userEmail.isNullOrBlank()) {
                                    "E-mail associado: $userEmail"
                                } else {
                                    "Telemóvel associado: $userDisplayName"
                                },
                                style = Typography.bodyMedium,
                                color = ElectricTeal
                            )
                        }
                    }

                    Text("Nome Completo", style = Typography.bodyMedium, color = WarmWhite, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        placeholder = { Text("Digite seu nome completo", color = SoftGray) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = SoftGray) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = WarmWhite,
                            unfocusedTextColor = WarmWhite,
                            focusedContainerColor = DarkCardSurface,
                            unfocusedContainerColor = DarkCardSurface,
                            focusedBorderColor = PadelLime,
                            unfocusedBorderColor = SoftGray.copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Text("E-mail", style = Typography.bodyMedium, color = WarmWhite, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        placeholder = { Text("Digite seu e-mail", color = SoftGray) },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = SoftGray) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_email_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = WarmWhite,
                            unfocusedTextColor = WarmWhite,
                            focusedContainerColor = DarkCardSurface,
                            unfocusedContainerColor = DarkCardSurface,
                            focusedBorderColor = PadelLime,
                            unfocusedBorderColor = SoftGray.copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Text("WhatsApp", style = Typography.bodyMedium, color = WarmWhite, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = whatsappPhone,
                        onValueChange = { whatsappPhone = it },
                        placeholder = { Text("Digite seu WhatsApp (ex: 923423061)", color = SoftGray) },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = SoftGray) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_phone_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = WarmWhite,
                            unfocusedTextColor = WarmWhite,
                            focusedContainerColor = DarkCardSurface,
                            unfocusedContainerColor = DarkCardSurface,
                            focusedBorderColor = PadelLime,
                            unfocusedBorderColor = SoftGray.copy(alpha = 0.25f)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Text("Categoria:", style = Typography.labelMedium, color = SoftGray)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Masculino", "Feminino").forEach { cat ->
                            val selected = category == cat
                            val catColor = if (cat == "Feminino") CategoryPink else CategoryBlue
                            FilterChip(
                                selected = selected,
                                onClick = { category = cat },
                                label = {
                                    Text(
                                        text = if (cat == "Masculino") "Masculino ♂" else "Feminino ♀",
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) DarkBackground else catColor
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = catColor,
                                    containerColor = DarkCardSurface
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = if (selected) catColor else catColor.copy(alpha = 0.45f),
                                    selectedBorderColor = catColor
                                ),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            isSaving = true
                            viewModel.saveAthleteProfile(
                                fullName = fullName,
                                whatsappPhone = whatsappPhone,
                                category = category,
                                position = athleteProfile?.position ?: "Ambos",
                                level = athleteProfile?.level ?: "Intermédio",
                                emailOverride = email,
                                onSuccess = {
                                    isSaving = false
                                    Toast.makeText(context, "Registo guardado na nuvem!", Toast.LENGTH_SHORT).show()
                                },
                                onError = { err ->
                                    isSaving = false
                                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                }
                            )
                        },
                        enabled = !isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = PadelLime, contentColor = DarkBackground),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_profile_btn")
                    ) {
                        Text(
                            text = if (isSaving) "A guardar..." else if (athleteProfile == null) "Concluir Registo" else "Atualizar Registo",
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                border = androidx.compose.foundation.BorderStroke(1.dp, CoralFine.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_btn")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, tint = CoralFine, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Terminar Sessão", color = CoralFine, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun RulesTab() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "REGRAS JORNADA - MISSA DE SÁBADO",
                style = Typography.headlineMedium.copy(fontSize = 20.sp),
                color = PadelLime
            )
        }

        item {
            RuleSectionCard(
                title = "1. HORÁRIO E CONCENTRAÇÃO",
                color = ElectricTeal,
                content = buildAnnotatedString {
                    append("O horário oficial dos jogos é a partir das ")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = PadelLime)) { append("10:30") }
                    append(".\n\nA concentração dos atletas e verificação de presenças deve ser feita obrigatoriamente até às ")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = PadelLime)) { append("10:15") }
                    append(".")
                }
            )
        }

        item {
            RuleSectionCard(
                title = "2. ATRASOS DE GRUPO",
                color = AlertGold,
                content = buildAnnotatedString {
                    append("Atrasos no dia do jogo deverão ser comunicados exclusivamente via ")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = WarmWhite)) { append("TELEFONE") }
                    append(".\n\nNota importante: a partir das ")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = AlertGold)) { append("10:15") }
                    append(" já não estaremos atentos ao feed de conversa ou mensagens no Grupo de conversação.\n\n")
                    append("Todo participante que esteja atrasado será substituído(a) pelo(a) suplente que se encontrar no clube. Em caso de o(a) jogador(a) inscrito(a), encontre o(a) suplente já em campo, o jogador(a) inscrito(a) perde automaticamente o seu lugar.")
                }
            )
        }

        item {
            RuleSectionCard(
                title = "3. POLÍTICA DE CANCELAMENTO & MULTAS",
                color = CoralFine,
                content = buildAnnotatedString {
                    append("O cancelamento da tua inscrição está estritamente sujeito a multas financeiras:\n\n")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = WarmWhite)) {
                        append("❌ Cancelamento até 24 Horas antes ")
                    }
                    append("do horário dos jogos:\n")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = CoralFine)) {
                        append("Multa de 4.000 Kz.\n\n")
                    }
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = WarmWhite)) {
                        append("❌ Cancelamento após o lançamento da lista ")
                    }
                    append("e até antes do início dos jogos:\n")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = CoralFine)) {
                        append("Multa de 14.500 Kz.\n\n")
                    }
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = WarmWhite)) {
                        append("❌ Desistência depois da 00h00 ")
                    }
                    append("sujeito a pagamento do valor completo de um campo:\n")
                    withStyle(style = SpanStyle(fontWeight = FontWeight.Bold, color = CoralFine)) {
                        append("Multa de 28.000 Kz.")
                    }
                }
            )
        }
    }
}

@Composable
fun RuleSectionCard(
    title: String,
    color: Color,
    content: AnnotatedString
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = Typography.titleLarge.copy(fontSize = 14.sp),
                color = color,
                fontWeight = FontWeight.Black
            )
            HorizontalDivider(color = DarkCardSurface, thickness = 1.dp)
            Text(
                text = content,
                style = Typography.bodyLarge,
                color = WarmWhite
            )
        }
    }
}

@Composable
fun PaymentsTab() {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    val ibanStr = "AO06 0060 0148 0100 3690 7428 8"
    val cleanedIban = ibanStr.replace(" ", "")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "DADOS DE PAGAMENTO",
                style = Typography.headlineMedium.copy(fontSize = 20.sp),
                color = PadelLime
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Utiliza as informações abaixo para regularizar as tuas quotas, inscrições e multas regulamentares para o fundo oficial do Tá Cuiar Padel Team.",
                style = Typography.bodyLarge,
                color = SoftGray
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "STANDARD BANK",
                        style = Typography.headlineMedium.copy(fontSize = 24.sp, fontWeight = FontWeight.Black),
                        color = WarmWhite
                    )

                    HorizontalDivider(color = DarkCardSurface, thickness = 1.dp)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TITULAR DA CONTA:", style = Typography.labelMedium, color = SoftGray)
                        Text(
                            text = "Sérgio Vânio Guerreiro Miranda",
                            style = Typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = WarmWhite
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("IBAN DE TRANSFERÊNCIA:", style = Typography.labelMedium, color = SoftGray)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(DarkCardSurface)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = ibanStr,
                                style = Typography.labelMedium.copy(fontSize = 14.sp),
                                color = PadelLime,
                                modifier = Modifier.align(Alignment.CenterStart)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(cleanedIban))
                            Toast.makeText(context, "IBAN Copiado!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PadelLime, contentColor = DarkBackground),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("copy_iban_btn")
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Copiar IBAN Completo", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_multicaixa_express),
                            contentDescription = "Multicaixa Express Logo",
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop
                        )

                        Column {
                            Text(
                                text = "MULTICAIXA EXPRESS",
                                style = Typography.titleLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = WarmWhite
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Telemóvel: 923 423 061",
                                style = Typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = PadelLime
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Aceita transferências diretas via Express.",
                                style = Typography.bodyMedium,
                                color = SoftGray
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString("923423061"))
                            Toast.makeText(context, "Telemóvel Copiado!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("copy_phone_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(DarkCardSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copiar Telemóvel",
                                tint = WarmWhite,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FameTab(
    winners: List<Winner>,
    viewModel: PadelViewModel
) {
    var title by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var score by remember { mutableStateOf("") }
    var selectedImageUri by remember { mutableStateOf<String?>(null) }
    var isFormExpanded by remember { mutableStateOf(false) }

    val context = LocalContext.current

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Non-persistable URI grants still remain valid during active session
            }
            selectedImageUri = uri.toString()
            Toast.makeText(context, "Foto selecionada com sucesso!", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "HALL OF FAME 🏆",
                        style = Typography.headlineMedium.copy(fontSize = 20.sp),
                        color = PadelLime
                    )
                    Text(
                        text = "Celebração das lendas e vencedores da Missa.",
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )
                }

                Button(
                    onClick = { isFormExpanded = !isFormExpanded },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFormExpanded) CoralFine else ElectricTeal,
                        contentColor = DarkBackground
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("toggle_fame_form_btn")
                ) {
                    Text(if (isFormExpanded) "Fechar" else "Subir Campeão", fontWeight = FontWeight.Bold)
                }
            }
        }

        if (isFormExpanded) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("REGISTAR NOVOS VENCEDORES", style = Typography.labelMedium, color = PadelLime)

                        TextField(
                            value = title,
                            onValueChange = { title = it },
                            placeholder = { Text("Nome da Final (ex: Missa A - Campo 4)", color = SoftGray) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winner_title_input"),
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextField(
                                value = p1,
                                onValueChange = { p1 = it },
                                placeholder = { Text("Jogador 1", color = SoftGray) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("winner_p1_input"),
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

                            TextField(
                                value = p2,
                                onValueChange = { p2 = it },
                                placeholder = { Text("Jogador 2", color = SoftGray) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("winner_p2_input"),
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
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextField(
                                value = score,
                                onValueChange = { score = it },
                                placeholder = { Text("Resultado (ex: 6-4)", color = SoftGray) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("winner_score_input"),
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
                                    pickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricTeal,
                                    contentColor = DarkBackground
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                            ) {
                                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedImageUri != null) "Com Foto" else "Foto",
                                    maxLines = 1,
                                    style = Typography.bodyMedium.copy(fontSize = 12.sp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (p1.trim().isEmpty() || p2.trim().isEmpty()) {
                                    Toast.makeText(context, "Por favor introduz o nome de ambos os jogadores!", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                val displayTitle = title.trim().ifEmpty { "Super Campeões" }
                                val displayScore = score.trim().ifEmpty { "Vencedores" }
                                viewModel.addWinner(
                                    title = displayTitle,
                                    date = "Lançado no Sábado",
                                    p1 = p1.trim(),
                                    p2 = p2.trim(),
                                    score = displayScore,
                                    imageUri = selectedImageUri
                                )
                                Toast.makeText(context, "Campeões gravados com sucesso!", Toast.LENGTH_SHORT).show()
                                p1 = ""
                                p2 = ""
                                score = ""
                                title = ""
                                selectedImageUri = null
                                isFormExpanded = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PadelLime, contentColor = DarkBackground),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_winner_btn")
                        ) {
                            Text("Adicionar Lendas", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (winners.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkSurface)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Sem registros no Hall of Fame.", color = SoftGray, style = Typography.bodyLarge)
                }
            }
        } else {
            items(
                items = winners,
                key = { it.docId.ifEmpty { "${it.title}_${it.player1}_${it.player2}" } }
            ) { winner ->
                WinnerCardItem(winner = winner, onDelete = { viewModel.removeWinner(winner) })
            }
        }
    }
}

@Composable
fun WinnerCardItem(
    winner: Winner,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ElectricTeal.copy(alpha = 0.4f), DarkCardSurface)
                        )
                    )
            ) {
                if (winner.imageUri != null) {
                    AsyncImage(
                        model = winner.imageUri,
                        contentDescription = "Foto dos Vencedores",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = PadelLime,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "TÁ CUIAR PADEL TEAM",
                                style = Typography.labelMedium,
                                color = ElectricTeal,
                                letterSpacing = 2.sp
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkBackground.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Remover do Hall of Fame",
                            tint = CoralFine,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(DarkBackground.copy(alpha = 0.85f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = winner.score,
                        style = Typography.labelMedium,
                        color = PadelLime,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = winner.title,
                        style = Typography.titleLarge,
                        color = WarmWhite,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = winner.date,
                        style = Typography.bodyMedium,
                        color = SoftGray
                    )
                }

                HorizontalDivider(color = DarkCardSurface, thickness = 1.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = PadelLime,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${winner.player1}  &  ${winner.player2}",
                        style = Typography.bodyLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            letterSpacing = 0.5.sp
                        ),
                        color = WarmWhite
                    )
                }
            }
        }
    }
}
