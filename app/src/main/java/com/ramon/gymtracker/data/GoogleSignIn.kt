package com.ramon.gymtracker.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.ramon.gymtracker.domain.AccountRules

/**
 * Muestra el selector de cuentas de Google del sistema y devuelve el "ID token" de la cuenta
 * elegida (lo verifica el servidor). Devuelve null si el usuario cerró el selector.
 * [activityContext] debe ser la Activity (el selector se dibuja encima de ella).
 */
suspend fun requestGoogleIdToken(activityContext: Context): String? {
    val option = GetSignInWithGoogleOption.Builder(AccountRules.GOOGLE_WEB_CLIENT_ID).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val credential = try {
        CredentialManager.create(activityContext).getCredential(activityContext, request).credential
    } catch (e: GetCredentialCancellationException) {
        return null
    } catch (e: NoCredentialException) {
        throw AccountException("No hay una cuenta de Google en este teléfono. Agrégala en Ajustes del sistema.")
    } catch (e: GetCredentialException) {
        throw AccountException("No se pudo abrir el inicio de sesión de Google. Intenta de nuevo.")
    }
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        return GoogleIdTokenCredential.createFrom(credential.data).idToken
    }
    throw AccountException("Google respondió algo inesperado. Intenta de nuevo.")
}
