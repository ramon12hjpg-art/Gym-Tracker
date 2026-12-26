package com.ramon.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.AccountException
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.AccountState
import com.ramon.gymtracker.data.PendingGoogleAccount
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.requestGoogleIdToken
import com.ramon.gymtracker.domain.AccountRules
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ListRow
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.theme.Blue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AccountViewModel(
    private val repository: AccountRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<AccountState?> = repository.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    /** Cuenta de Google nueva esperando que el usuario elija su @usuario. */
    private val _pendingGoogle = MutableStateFlow<PendingGoogleAccount?>(null)
    val pendingGoogle: StateFlow<PendingGoogleAccount?> = _pendingGoogle.asStateFlow()

    init {
        // Al abrir la pantalla se renuevan la sesión y los datos; sin señal no pasa nada.
        viewModelScope.launch {
            if (repository.state.first().session != null) runCatching { repository.refresh() }
                .onFailure { e -> if (e is AccountException && e.sessionExpired) _message.value = e.message }
        }
    }

    fun register(email: String, password: String, username: String, name: String, onDone: () -> Unit) =
        run("Cuenta creada", onDone) { repository.register(email, password, username, name) }

    fun login(identity: String, password: String, onDone: () -> Unit) =
        run("Sesión iniciada", onDone) { repository.login(identity, password) }

    /** [fetchToken] abre el selector de Google; null = el usuario lo cerró. */
    fun loginWithGoogle(fetchToken: suspend () -> String?) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching {
                val token = fetchToken() ?: return@runCatching false
                val pending = repository.loginWithGoogle(token)
                _pendingGoogle.value = pending
                pending == null
            }.onSuccess { loggedIn -> if (loggedIn) { useAccountNameIfMissing(); _message.value = "Sesión iniciada con Google" } }
                .onFailure { _message.value = it.message ?: "No se pudo iniciar sesión con Google" }
            _busy.value = false
        }
    }

    fun finishGoogle(username: String, name: String) {
        val pending = _pendingGoogle.value ?: return
        run("Cuenta creada con Google", { _pendingGoogle.value = null }) {
            repository.finishGoogleAccount(pending, username, name)
        }
    }

    fun cancelGoogle() { _pendingGoogle.value = null }

    fun updateProfile(username: String, name: String, onDone: () -> Unit) =
        run("Datos actualizados", onDone) { repository.updateProfile(username, name) }

    fun logout() = run("Sesión cerrada", {}) { repository.logout() }

    fun deleteAccount() = run("Cuenta eliminada del servidor", {}) { repository.deleteAccount() }

    private fun run(success: String, onDone: () -> Unit, task: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { task() }
                .onSuccess { useAccountNameIfMissing(); _message.value = success; onDone() }
                .onFailure { _message.value = it.message ?: "No se pudo completar la operación" }
            _busy.value = false
        }
    }

    /** Si nunca se puso nombre para el saludo de Inicio, se usa el de la cuenta. */
    private suspend fun useAccountNameIfMissing() {
        val session = repository.state.first().session ?: return
        if (settings.settings.first().userName.isNullOrBlank()) {
            settings.setUserName(session.name.ifBlank { session.username })
        }
    }
}

private enum class AccountMode { LOGIN, REGISTER }

@Composable
fun AccountScreen(onBack: () -> Unit, startGoogle: Boolean = false, onLoggedIn: () -> Unit = {}) {
    val viewModel = appViewModel { c, _ -> AccountViewModel(c.accountRepository, c.settingsRepository) }
    val pendingGoogle by viewModel.pendingGoogle.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val google = { viewModel.loginWithGoogle { requestGoogleIdToken(context) } }
    // Desde la bienvenida de Inicio: abre el selector de Google una sola vez.
    var googleStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (startGoogle && !googleStarted) { googleStarted = true; google() } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }

    // Avisa una vez cuando se pasa de "sin sesión" a "con sesión" en esta pantalla.
    var sawLoggedOut by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state?.session == null, state == null) {
        val s = state ?: return@LaunchedEffect
        if (s.session == null) sawLoggedOut = true
        else if (sawLoggedOut) { sawLoggedOut = false; onLoggedIn() }
    }
    var showEdit by rememberSaveable { mutableStateOf(false) }
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Scaffold(topBar = { GymTopBar("Cuenta", onBack = onBack) }, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        val s = state ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val session = s.session
            if (session == null) {
                item { AccountIntro() }
                item { GoogleButton(busy = busy, onClick = google) }
                item { SignInForm(busy = busy, viewModel = viewModel) }
            } else {
                item { SectionTitle("Tu cuenta") }
                item {
                    GymCard {
                        ListRow(
                            title = session.name.ifBlank { "Sin nombre" },
                            subtitle = "Nombre visible",
                            leading = { Icon(Icons.Rounded.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { showEdit = true },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ListRow(
                            title = "@${session.username}",
                            subtitle = "Nombre de usuario (así te encuentran tus amigos)",
                            leading = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { showEdit = true },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ListRow(
                            title = session.email,
                            subtitle = "Correo (no lo ve nadie más)",
                            leading = { Icon(Icons.Rounded.Email, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                        )
                    }
                }
                item {
                    Text(
                        "Por ahora la cuenta solo te identifica. Tus entrenamientos, fotos y medidas siguen " +
                            "guardados únicamente en este teléfono; más adelante podrás elegir qué publicar para tus amigos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item { SectionTitle("Sesión") }
                item {
                    GymCard {
                        ListRow(
                            title = "Cerrar sesión",
                            subtitle = "Solo en este teléfono; tus datos no se borran",
                            leading = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = Blue) },
                            onClick = { confirmLogout = true },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ListRow(
                            title = "Eliminar cuenta",
                            subtitle = "Borra tu cuenta del servidor; lo guardado en el teléfono se conserva",
                            leading = { Icon(Icons.Rounded.PersonOff, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { confirmDelete = true },
                        )
                    }
                }
            }
            if (busy) item { CircularProgressIndicator(Modifier.padding(8.dp)) }
        }
    }

    val session = state?.session
    if (showEdit && session != null) {
        ProfileEditDialog(
            initialUsername = session.username,
            initialName = session.name,
            busy = busy,
            onDismiss = { showEdit = false },
            onSave = { username, name -> viewModel.updateProfile(username, name) { showEdit = false } },
        )
    }
    pendingGoogle?.let { pending ->
        ProfileEditDialog(
            title = "Elige tu nombre de usuario",
            intro = "Así te encontrarán tus amigos. Puedes cambiarlo después.",
            initialUsername = "",
            initialName = pending.suggestedName,
            busy = busy,
            onDismiss = viewModel::cancelGoogle,
            onSave = viewModel::finishGoogle,
        )
    }
    if (confirmLogout) {
        ConfirmDialog(
            title = "Cerrar sesión",
            message = "Se cerrará la sesión en este teléfono. Tus entrenamientos y fotos no se tocan.",
            confirmText = "Cerrar sesión",
            onConfirm = { viewModel.logout() },
            onDismiss = { confirmLogout = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar cuenta",
            message = "Se borrará tu cuenta del servidor y tu nombre de usuario quedará libre. Esto no se puede deshacer. " +
                "Los datos guardados en este teléfono no se borran.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { viewModel.deleteAccount() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AccountIntro() {
    Column {
        Text("Cuenta opcional", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "La app funciona igual sin cuenta. La cuenta servirá para agregar amigos y compartir tus " +
                "entrenamientos cuando tú lo decidas. Tus fotos y medidas nunca se suben solas.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GoogleButton(busy: Boolean, onClick: () -> Unit) {
    GymCard {
        OutlinedButton(onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Continuar con Google")
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "Sin contraseña nueva: usa la cuenta de Google de este teléfono. O usa tu correo abajo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SignInForm(busy: Boolean, viewModel: AccountViewModel) {
    var mode by rememberSaveable { mutableStateOf(AccountMode.LOGIN) }
    var email by rememberSaveable { mutableStateOf("") }
    var identity by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }

    GymCard {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            AccountMode.entries.forEachIndexed { index, m ->
                SegmentedButton(
                    selected = mode == m,
                    onClick = { mode = m; tried = false },
                    shape = SegmentedButtonDefaults.itemShape(index, AccountMode.entries.size),
                    icon = {},
                ) { Text(if (m == AccountMode.LOGIN) "Iniciar sesión" else "Crear cuenta") }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (mode == AccountMode.LOGIN) {
            OutlinedTextField(
                value = identity,
                onValueChange = { identity = it.take(100) },
                label = { Text("Correo o nombre de usuario") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            PasswordField(password, { password = it }, error = null)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { viewModel.login(identity, password) { password = "" } },
                enabled = !busy && identity.isNotBlank() && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Iniciar sesión") }
        } else {
            val normalized = AccountRules.normalizeUsername(username)
            val usernameError = if (tried || username.isNotEmpty()) AccountRules.usernameError(normalized) else null
            val emailError = if (tried) AccountRules.emailError(email) else null
            val passwordError = if (tried || password.isNotEmpty()) AccountRules.passwordError(password) else null
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.take(100) },
                label = { Text("Correo") },
                singleLine = true,
                isError = emailError != null,
                supportingText = { Text(emailError ?: "Solo lo ves tú; sirve para iniciar sesión") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = username,
                onValueChange = { username = it.take(AccountRules.USERNAME_MAX) },
                label = { Text("Nombre de usuario") },
                prefix = { Text("@") },
                singleLine = true,
                isError = usernameError != null,
                supportingText = { Text(usernameError ?: "Así te encuentran tus amigos") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(AccountRules.NAME_MAX) },
                label = { Text("Nombre visible (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            PasswordField(password, { password = it }, error = passwordError)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    tried = true
                    val valid = AccountRules.emailError(email) == null &&
                        AccountRules.usernameError(normalized) == null &&
                        AccountRules.passwordError(password) == null
                    if (valid) viewModel.register(email, password, normalized, name) { password = "" }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Crear cuenta") }
            Spacer(Modifier.height(8.dp))
            Text(
                "Anota tu contraseña: por ahora no hay forma de recuperarla por correo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, error: String?) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(72)) },
        label = { Text("Contraseña") },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProfileEditDialog(
    title: String = "Editar cuenta",
    intro: String? = null,
    initialUsername: String,
    initialName: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var username by rememberSaveable { mutableStateOf(initialUsername) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    val normalized = AccountRules.normalizeUsername(username)
    val error = AccountRules.usernameError(normalized)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                intro?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.take(AccountRules.USERNAME_MAX) },
                    label = { Text("Nombre de usuario") },
                    prefix = { Text("@") },
                    singleLine = true,
                    isError = error != null && username.isNotEmpty(),
                    supportingText = error?.takeIf { username.isNotEmpty() }?.let { { Text(it) } },
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(AccountRules.NAME_MAX) },
                    label = { Text("Nombre visible") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(normalized, name) }, enabled = !busy && error == null) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
