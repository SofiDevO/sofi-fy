package com.sofi.music.feature.jam

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.common.formatTime
import com.sofi.music.core.designsystem.components.GlassPresets
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.feature.jam.protocol.JamPermissionsDto
import com.sofi.music.feature.jam.protocol.JamQueueEntryDto
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JamScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JamViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val results by viewModel.searchResults.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val bottomPadding = LocalPlayerBottomPadding.current
    val gutter = LocalAdaptiveGutter.current

    var selectedProviderId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(providers) {
        if (selectedProviderId == null || providers.none { it.providerId == selectedProviderId }) {
            selectedProviderId = providers.firstOrNull()?.providerId
        }
    }
    val selectedProvider = providers.firstOrNull { it.providerId == selectedProviderId }

    var displayName by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var guestQuery by rememberSaveable { mutableStateOf("") }
    var joinTarget by remember { mutableStateOf<DiscoveredHost?>(null) }
    var joinPin by remember { mutableStateOf("") }
    var showManualJoin by rememberSaveable { mutableStateOf(false) }

    // Auto-discover nearby Jams as soon as the provider is known and the
    // screen is idle; stop listening when leaving the screen.
    LaunchedEffect(selectedProviderId, state.mode) {
        val providerId = selectedProviderId ?: return@LaunchedEffect
        if ((state.mode == JamMode.IDLE || state.mode == JamMode.ENDED) && !state.discovering) {
            viewModel.startDiscovery(providerId)
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.stopDiscovery() }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Jam LAN", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            "Back",
                            tint = colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = gutter),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            // Extra clearance above the floating mini player so the last
            // Jam controls are fully visible when scrolled to the end.
            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 48.dp),
        ) {
            if (providers.isEmpty()) {
                item {
                    JamCard {
                        Text(
                            "La Jam LAN solo está disponible con servidores Navidrome configurados. " +
                                "Jellyfin y la música local todavía no son compatibles.",
                            color = colors.textSecondary,
                        )
                    }
                }
                return@LazyColumn
            }

            state.error?.let { error ->
                item {
                    JamCard {
                        Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            state.message?.let { message ->
                item {
                    JamCard {
                        Text(message, color = colors.textPrimary)
                    }
                }
            }

            when (state.mode) {
                JamMode.IDLE, JamMode.ENDED -> {
                    item {
                        JamCard {
                            Text(
                                "Escucha compartida en la misma red Wi-Fi. " +
                                    "Solo el anfitrión reproduce música; los invitados añaden pistas y votan para saltar.",
                                color = colors.textSecondary,
                            )
                            Spacer(Modifier.height(10.dp))
                            if (providers.size > 1) {
                                Text(
                                    "Servidor Navidrome",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                providers.forEach { option ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedProviderId = option.providerId },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = option.providerId == selectedProviderId,
                                            onClick = { selectedProviderId = option.providerId },
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(option.name, color = colors.textPrimary)
                                            Text(
                                                option.serverUrl,
                                                color = colors.textSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            } else {
                                selectedProvider?.let { option ->
                                    Text(
                                        "Servidor: ${option.name}",
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { if (it.length <= 32) displayName = it },
                                label = { Text("Tu nombre") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    item {
                        JamCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Devices, null, tint = LocalAccent.current)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Anfitrión",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Crea una Jam con el servidor seleccionado. Comparte la IP, el puerto y el PIN de 6 dígitos.",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    selectedProviderId?.let { viewModel.startHost(it, displayName) }
                                },
                                enabled = selectedProvider != null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Iniciar Jam como anfitrión")
                            }
                        }
                    }

                    item {
                        JamCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Group, null, tint = LocalAccent.current)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Unirse a una Jam",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            if (state.discovering) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = LocalAccent.current,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Buscando Jams en tu red Wi-Fi…",
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Misma red y mismo servidor Navidrome que el anfitrión. " +
                                        "Toca una Jam para unirte con el PIN.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                )
                            } else {
                                Text(
                                    if (state.discoveredHosts.isEmpty())
                                        "Búsqueda detenida. Vuelve a buscar para encontrar Jams cercanas."
                                    else "Jams encontradas en tu red:",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }

                            state.discoveredHosts.forEach { host ->
                                Spacer(Modifier.height(8.dp))
                                GlassSurface(
                                    style = GlassPresets.Chip,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                joinPin = ""
                                                joinTarget = host
                                            }
                                            .padding(12.dp),
                                    ) {
                                        Text(
                                            host.hostName,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            "${host.addressLabel} · Toca para unirte con PIN",
                                            color = colors.textSecondary,
                                            fontSize = 12.sp,
                                        )
                                    }
                                }
                            }
                            if (state.discovering && state.discoveredHosts.isEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Aún no aparece ninguna Jam. Mantén la búsqueda o pide al anfitrión que inicie la suya.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            if (state.discovering) {
                                OutlinedButton(
                                    onClick = viewModel::stopDiscovery,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Detener búsqueda") }
                            } else {
                                Button(
                                    onClick = {
                                        selectedProviderId?.let { viewModel.startDiscovery(it) }
                                    },
                                    enabled = selectedProvider != null,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Default.Wifi, null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Buscar Jams cercanas")
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = { showManualJoin = !showManualJoin },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (showManualJoin) "Ocultar conexión manual"
                                    else "¿No aparece? Escribir IP:puerto manual",
                                    color = LocalAccent.current,
                                )
                            }

                            if (showManualJoin) {
                                Spacer(Modifier.height(4.dp))
                                OutlinedTextField(
                                    value = address,
                                    onValueChange = { address = it.take(64) },
                                    label = { Text("IP:puerto del anfitrión") },
                                    placeholder = { Text("192.168.1.20:8899") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = pin,
                                    onValueChange = { value ->
                                        pin = value.filter { it.isDigit() }.take(6)
                                    },
                                    label = { Text("PIN de 6 dígitos") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        selectedProviderId?.let {
                                            viewModel.joinHost(it, address, pin, displayName)
                                        }
                                    },
                                    enabled = selectedProvider != null &&
                                        address.isNotBlank() && pin.length == 6,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Unirme con IP") }
                            }
                        }
                    }
                }

                JamMode.GUEST_JOINING, JamMode.GUEST_PENDING -> {
                    item {
                        JamCard {
                            Text(
                                if (state.mode == JamMode.GUEST_PENDING)
                                    "Esperando aprobación de ${state.hostName.ifBlank { "el anfitrión" }}…"
                                else "Conectando con ${state.hostAddress.orEmpty()}:${state.hostPort ?: 0}…",
                                color = colors.textPrimary,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = viewModel::leaveOrEndSession,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Cancelar") }
                        }
                    }
                }

                JamMode.HOSTING -> {
                    item {
                        JamCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, null, tint = LocalAccent.current)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Anfitrión: ${state.hostName}",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("PIN de acceso", color = colors.textSecondary, fontSize = 12.sp)
                            Text(
                                state.pin ?: "------",
                                color = LocalAccent.current,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 6.sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Dirección: ${state.hostAddress.orEmpty()}:${state.hostPort ?: 0}",
                                color = colors.textPrimary,
                            )
                            Text(
                                "Los invitados deben estar en la misma red y usar tu mismo servidor Navidrome.",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = viewModel::leaveOrEndSession,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Terminar Jam") }
                        }
                    }

                    if (state.pendingRequests.isNotEmpty()) {
                        item {
                            JamCard {
                                Text(
                                    "Solicitudes pendientes",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                state.pendingRequests.forEach { pending ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            pending.name,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = { viewModel.approveGuest(pending.id) }) {
                                            Icon(
                                                Icons.Default.Check,
                                                "Aprobar",
                                                tint = LocalAccent.current,
                                            )
                                        }
                                        IconButton(onClick = { viewModel.rejectGuest(pending.id) }) {
                                            Icon(
                                                Icons.Default.Close,
                                                "Rechazar",
                                                tint = colors.textSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        JamCard {
                            Text(
                                "Invitados (${state.participants.size})",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (state.participants.isEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Aún no hay invitados conectados.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            state.participants.forEach { participant ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        participant.name,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = { viewModel.kickGuest(participant.guestId) },
                                    ) { Text("Expulsar") }
                                }
                            }
                        }
                    }

                    item {
                        JamCard {
                            Text(
                                "Permisos de invitados",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            PermissionRow(
                                title = "Añadir pistas a la cola",
                                checked = state.permissions.allowGuestAdd,
                                onCheckedChange = viewModel::setGuestAddAllowed,
                            )
                            PermissionRow(
                                title = "Votar para saltar",
                                checked = state.permissions.allowVoteSkip,
                                onCheckedChange = viewModel::setVoteSkipAllowed,
                            )
                            Text(
                                "Mayoría para saltar: ${state.permissions.voteSkipThresholdPercent}%",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                            )
                            Slider(
                                value = state.permissions.voteSkipThresholdPercent.toFloat(),
                                onValueChange = {
                                    viewModel.setVoteSkipThresholdPercent(it.roundToInt())
                                },
                                valueRange = 10f..100f,
                            )
                        }
                    }

                    item {
                        JamCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SkipNext, null, tint = LocalAccent.current)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Reproducción del anfitrión",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val now = state.snapshot?.nowPlaying
                            if (now == null) {
                                Text(
                                    "No hay una pista sonando todavía.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            } else {
                                Text(now.title, color = colors.textPrimary)
                                Text(
                                    "${now.artist} · ${now.album} · añadida por ${now.addedByName}",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = viewModel::hostSkipCurrent) {
                                    Text("Saltar pista")
                                }
                            }
                        }
                    }

                    item {
                        QueueCard(
                            entries = state.snapshot?.queue.orEmpty(),
                            currentEntryId = state.snapshot?.currentEntryId,
                        )
                    }
                }

                JamMode.GUEST_CONNECTED -> {
                    item {
                        JamCard {
                            Text(
                                "Conectado a la Jam de ${state.hostName}",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Controlas la cola; la música solo suena en el dispositivo anfitrión.",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = viewModel::leaveOrEndSession,
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Salir de la Jam") }
                        }
                    }

                    item {
                        JamCard {
                            Text(
                                "Ahora suena",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            val now = state.snapshot?.nowPlaying
                            if (now == null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "El anfitrión no está reproduciendo nada.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            } else {
                                Spacer(Modifier.height(6.dp))
                                Text(now.title, color = colors.textPrimary)
                                Text(
                                    "${now.artist} · ${now.album}",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    "Añadida por ${now.addedByName} · ${formatTime(now.durationMs)}",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                )
                                if (state.permissions.allowVoteSkip) {
                                    Spacer(Modifier.height(8.dp))
                                    val snap = state.snapshot
                                    Text(
                                        "Votos para saltar: ${snap?.votes ?: 0}/${snap?.requiredVotes ?: 0}",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Button(
                                        onClick = viewModel::guestVoteSkip,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.Flag, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Votar para saltar")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        JamCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Group, null, tint = LocalAccent.current)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Participantes (${state.participants.size + 1})",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Anfitrión: ${state.hostName}",
                                color = colors.textSecondary,
                                fontSize = 13.sp,
                            )
                            state.participants.forEach { participant ->
                                Text(
                                    "Invitado: ${participant.name}",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }

                    item {
                        JamCard {
                            Text(
                                "Cola compartida",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(8.dp))
                            val entries = state.snapshot?.queue.orEmpty()
                            if (entries.isEmpty()) {
                                Text(
                                    "La cola está vacía.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                            entries.forEach { entry ->
                                QueueRow(entry, entry.entryId == state.snapshot?.currentEntryId)
                            }
                        }
                    }

                    item {
                        JamCard {
                            Text(
                                "Añadir pistas",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (!state.permissions.allowGuestAdd) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "El anfitrión desactivó añadir pistas.",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                )
                            } else {
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = guestQuery,
                                    onValueChange = { value ->
                                        guestQuery = value.take(80)
                                        viewModel.searchGuestLibrary(value)
                                    },
                                    label = { Text("Buscar en tu biblioteca Navidrome") },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (searching) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Buscando…",
                                        color = colors.textSecondary,
                                        fontSize = 13.sp,
                                    )
                                }
                                results.forEach { result ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                result.title,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${result.artist} · ${result.album} · ${formatTime(result.durationMs)}",
                                                color = colors.textSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.guestAddTrack(result.remoteSongId) },
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                "Añadir",
                                                tint = LocalAccent.current,
                                            )
                                        }
                                    }
                                }
                                if (guestQuery.trim().length >= 2 && !searching && results.isEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Sin resultados en este servidor.",
                                        color = colors.textSecondary,
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        }
                    }

                    item {
                        JamCard {
                            PermissionRow(
                                title = "Escuchar también en este dispositivo (experimental)",
                                subtitle = "Reproduce la misma pista con tu propia conexión. Puede desincronizarse.",
                                checked = state.experimentalListen,
                                onCheckedChange = viewModel::setExperimentalListening,
                            )
                        }
                    }
                }
            }
        }
    }

    joinTarget?.let { host ->
        AlertDialog(
            onDismissRequest = {
                joinTarget = null
                joinPin = ""
            },
            title = {
                Text("Unirse a la Jam de ${host.hostName}", color = colors.textPrimary)
            },
            text = {
                Column {
                    Text(
                        "Escribe el PIN de 6 dígitos que muestra el anfitrión.",
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        host.addressLabel,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = joinPin,
                        onValueChange = { value ->
                            joinPin = value.filter { it.isDigit() }.take(6)
                        },
                        label = { Text("PIN de 6 dígitos") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = joinPin.length == 6 && selectedProviderId != null,
                    onClick = {
                        selectedProviderId?.let { providerId ->
                            viewModel.joinHost(
                                providerId = providerId,
                                address = host.addressLabel,
                                pin = joinPin,
                                displayName = displayName,
                            )
                        }
                        joinTarget = null
                        joinPin = ""
                    },
                ) { Text("Unirme") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        joinTarget = null
                        joinPin = ""
                    },
                ) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun JamCard(content: @Composable () -> Unit) {
    GlassSurface(
        style = GlassPresets.Card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) { content() }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    val colors = LocalBaseThemeColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.textPrimary)
            if (subtitle != null) {
                Text(subtitle, color = colors.textSecondary, fontSize = 12.sp)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun QueueCard(
    entries: List<JamQueueEntryDto>,
    currentEntryId: String?,
) {
    val colors = LocalBaseThemeColors.current
    JamCard {
        Text(
            "Cola compartida (${entries.size})",
            color = colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) {
            Text(
                "La cola está vacía.",
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        }
        entries.forEach { entry ->
            QueueRow(entry, entry.entryId == currentEntryId)
        }
    }
}

@Composable
private fun QueueRow(entry: JamQueueEntryDto, isCurrent: Boolean) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
    ) {
        Text(
            (if (isCurrent) "▶ " else "") + entry.title,
            color = if (isCurrent) accent else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "${entry.artist} · ${entry.album} · ${formatTime(entry.durationMs)} · ${entry.addedByName}",
            color = colors.textSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
