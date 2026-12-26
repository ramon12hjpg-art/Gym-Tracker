package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import com.ramon.gymtracker.GymTrackerApp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ramon.gymtracker.data.PublishedRoutine
import com.ramon.gymtracker.data.SocialUser
import com.ramon.gymtracker.domain.BaseRoutine
import com.ramon.gymtracker.domain.TrainingGoal
import com.ramon.gymtracker.domain.TrainingLevel
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.theme.Purple

/** Círculo con la inicial (no hay fotos de perfil en esta versión). */
@Composable
fun Avatar(user: SocialUser, size: Int = 40) {
    val context = LocalContext.current
    // La foto se descarga una vez a la caché; mientras tanto (o sin señal) se ve la inicial.
    val photo by produceState<java.io.File?>(null, user.avatarUrl) {
        value = if (user.avatarUrl.isEmpty()) null
        else (context.applicationContext as GymTrackerApp).container.remoteImages.file(user.avatarUrl)
    }
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        val file = photo
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = "Foto de ${user.displayName}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                user.displayName.trimStart('@').take(1).uppercase(),
                style = if (size >= 56) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

/** Imagen del servidor (se descarga una vez a la caché). Mientras carga ocupa su espacio vacío. */
@Composable
fun RemoteImage(url: String, contentDescription: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current
    val file by produceState<java.io.File?>(null, url) {
        value = (context.applicationContext as GymTrackerApp).container.remoteImages.file(url)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        file?.let { AsyncImage(model = it, contentDescription = contentDescription, contentScale = contentScale, modifier = Modifier.fillMaxSize()) }
    }
}

/** "2026-12-26 04:21:00.123Z" (fecha de PocketBase) → "26 dic, 04:21" en hora local. */
fun pbDate(created: String): String = runCatching {
    val local = java.time.Instant.parse(created.replace(' ', 'T')).atZone(java.time.ZoneId.systemDefault())
    local.format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", com.ramon.gymtracker.domain.SpanishLocale)).replace(".", "")
}.getOrDefault("")

@Composable
fun UserRow(user: SocialUser, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(user)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(user.displayName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "Ganar músculo · Principiante · 3 días". */
fun routineTags(goal: TrainingGoal?, level: TrainingLevel?, days: Int): String =
    listOfNotNull(goal?.label, level?.label, "$days ${if (days == 1) "día" else "días"}").joinToString(" · ")

@Composable
fun PublishedRoutineRow(routine: PublishedRoutine, showAuthor: Boolean, onClick: () -> Unit) {
    RoutineRowLayout(
        title = routine.title,
        tags = routineTags(routine.goal, routine.level, routine.days),
        author = if (showAuthor) routine.author?.let { "@${it.username}" } else null,
        copies = routine.copies,
        onClick = onClick,
    )
}

@Composable
fun BaseRoutineRow(routine: BaseRoutine, highlight: String? = null, onClick: () -> Unit) {
    RoutineRowLayout(
        title = routine.title,
        tags = routineTags(TrainingGoal.fromKey(routine.goal), TrainingLevel.fromKey(routine.level), routine.days),
        author = highlight ?: "Gym Tracker",
        copies = null,
        onClick = onClick,
    )
}

@Composable
private fun RoutineRowLayout(title: String, tags: String, author: String?, copies: Int?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(tags, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (author != null) Text(author, style = MaterialTheme.typography.bodySmall, color = Purple)
        }
        if (copies != null && copies > 0) {
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copias", modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text("$copies", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Para pantallas que necesitan cuenta. */
@Composable
fun LoginPrompt(message: String, onLogin: () -> Unit, onRecommend: (() -> Unit)? = null) {
    EmptyState(
        icon = Icons.Rounded.Groups,
        title = "Únete a la comunidad",
        message = message,
        action = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onLogin) { Text("Iniciar sesión o crear cuenta") }
                if (onRecommend != null) OutlinedButton(onClick = onRecommend) { Text("Ver rutinas recomendadas") }
            }
        },
    )
}

@Composable
fun SmallNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}
