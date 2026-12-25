package com.ramon.gymtracker.ui.lock

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Bloqueo de la app con la huella, el rostro o el PIN/patrón del teléfono (API del sistema, sin
 * librerías). No cifra nada: solo impide ver la app sin desbloquearla.
 */
object AppLock {
    private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** true si el teléfono tiene un bloqueo de pantalla o una huella/rostro configurados. */
    fun isAvailable(context: Context): Boolean = runCatching {
        context.getSystemService(BiometricManager::class.java)
            ?.canAuthenticate(AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    /**
     * Pide desbloquear. Si el teléfono ya no tiene ningún bloqueo configurado, deja pasar: así el
     * usuario nunca se queda fuera de sus propios datos.
     */
    fun authenticate(
        context: Context,
        title: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        if (!isAvailable(context)) {
            onSuccess()
            return
        }
        runCatching { showPrompt(context, title, onSuccess, onError) }
            .onFailure { onSuccess() } // Si el sistema falla, nunca dejar al usuario fuera.
    }

    private fun showPrompt(context: Context, title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val prompt = BiometricPrompt.Builder(context)
            .setTitle(title)
            .setSubtitle("Usa tu huella, tu rostro o el bloqueo de pantalla")
            .setAllowedAuthenticators(AUTHENTICATORS)
            .build()
        prompt.authenticate(
            CancellationSignal(),
            context.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) = onError(
                    when (errorCode) {
                        // Cancelado por el usuario: sin mensaje de error, queda el texto normal.
                        BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, BiometricPrompt.BIOMETRIC_ERROR_CANCELED -> ""
                        else -> errString?.toString() ?: "No se pudo desbloquear"
                    }
                )
            },
        )
    }
}

/** Pantalla que cubre la app mientras está bloqueada. Atrapa los toques y el botón Atrás. */
@Composable
fun LockScreen(message: String?, onUnlock: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.Fingerprint,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text(
            "Gym Tracker está bloqueada",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            message?.ifBlank { null } ?: "Desbloquea para ver tus entrenamientos, medidas y fotos.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(onClick = onUnlock, modifier = Modifier.fillMaxWidth()) { Text("Desbloquear") }
    }
}
