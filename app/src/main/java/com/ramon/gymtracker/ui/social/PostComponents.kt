package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ramon.gymtracker.data.FeedPost
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.WorkoutPostSummary
import com.ramon.gymtracker.domain.WorkoutPosts
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.toLocalDate
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.training.setSummaryWithUnit

/** Cuántos ejercicios se muestran en la tarjeta antes de "y N más". */
private const val VISIBLE_EXERCISES = 6

/**
 * Entrenamiento compartido en el Feed o en un perfil. Los pesos vienen en kg y se muestran en la
 * unidad de quien lo ve. [onDelete] solo en los propios.
 */
@Composable
fun PostCard(
    post: FeedPost,
    unit: WeightUnit,
    onOpenUser: ((String) -> Unit)?,
    onLike: () -> Unit,
    onDelete: (() -> Unit)?,
    /** Abre los comentarios; null en la propia pantalla de comentarios. */
    onOpenComments: (() -> Unit)? = null,
) {
    var confirmDelete by rememberSaveable(post.id) { mutableStateOf(false) }
    GymCard {
        Row(
            Modifier.fillMaxWidth()
                .then(if (onOpenUser != null && post.author != null) Modifier.clickable { onOpenUser(post.author.id) } else Modifier)
                .padding(start = 16.dp, end = 4.dp, top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            post.author?.let { Avatar(it, size = 36) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(post.author?.displayName ?: "Usuario", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(post.author?.let { "@${it.username}" }, if (post.isWorkout) post.summary?.startedAt?.toLocalDate()?.formatLong() else pbDate(post.created)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onDelete != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar del Feed", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        val summary = post.summary
        if (!post.isWorkout) {
            if (post.text.isNotBlank()) {
                Text(post.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            if (post.imageUrl.isNotEmpty()) {
                RemoteImage(
                    post.imageUrl,
                    contentDescription = "Foto de la publicación",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)),
                )
            }
        } else if (summary == null) {
            SmallNote("Este entrenamiento no se pudo leer. Actualiza la app.")
        } else {
            PostSummaryBody(summary, unit)
        }
        if (post.note.isNotBlank()) {
            Text(post.note, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onLike) {
            val liked = post.myLikeId != null
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = null,
                tint = if (liked) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                when (post.likes) { 0 -> "Me gusta"; 1 -> "1 me gusta"; else -> "${post.likes} me gusta" },
                color = if (liked) Green else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val commentsLabel = when (post.comments) { 0 -> "Comentar"; 1 -> "1 comentario"; else -> "${post.comments} comentarios" }
        if (onOpenComments != null) {
            TextButton(onClick = onOpenComments) {
                Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(commentsLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "Quitar del Feed",
            message = if (post.isWorkout) "Se borrará este entrenamiento del Feed con sus me gusta y comentarios. En tu historial no cambia nada."
            else "Se borrará esta publicación con sus me gusta y comentarios.",
            confirmText = "Quitar",
            destructive = true,
            onConfirm = { confirmDelete = false; onDelete() },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun PostSummaryBody(summary: WorkoutPostSummary, unit: WeightUnit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(WorkoutPosts.title(summary), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            summary.durationMinutes?.let { PostStat(formatMinutes(it), "Duración") }
            PostStat("${summary.exerciseCount}", "Ejercicios")
            PostStat("${summary.workingSets}", "Series")
            if (summary.volumeKg > 0) PostStat(unit.format(summary.volumeKg), "Volumen")
        }
        Spacer(Modifier.height(8.dp))
        summary.exercises.take(VISIBLE_EXERCISES).forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(e.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (e.bestKg > 0 || e.bestReps > 0) {
                    Text(
                        setSummaryWithUnit(e.bestKg, e.bestReps, unit, e.isTime),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val more = summary.exerciseCount - minOf(summary.exercises.size, VISIBLE_EXERCISES)
        if (more > 0) {
            Text(
                if (more == 1) "y 1 ejercicio más" else "y $more ejercicios más",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PostStat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatMinutes(minutes: Int): String =
    if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
