package com.chicken.mail.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.chicken.mail.ui.viewmodel.PendingUndoSend
import java.util.Calendar

data class TimePresetOption(
    val label: String,
    val subtitle: String,
    val targetEpochMs: Long
)

fun buildTimePresets(nowMs: Long = System.currentTimeMillis()): List<TimePresetOption> {
    val laterToday = nowMs + 3 * 60 * 60 * 1000L

    val tomorrowMorning = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 8)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    val thisWeekend = Calendar.getInstance().apply {
        timeInMillis = nowMs
        val daysToSat = ((Calendar.SATURDAY - get(Calendar.DAY_OF_WEEK) + 7) % 7).let { if (it == 0) 7 else it }
        add(Calendar.DAY_OF_YEAR, daysToSat)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    val nextWeek = Calendar.getInstance().apply {
        timeInMillis = nowMs
        val daysToMon = ((Calendar.MONDAY - get(Calendar.DAY_OF_WEEK) + 7) % 7).let { if (it == 0) 7 else it }
        add(Calendar.DAY_OF_YEAR, daysToMon)
        set(Calendar.HOUR_OF_DAY, 8)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
    }.timeInMillis

    return listOf(
        TimePresetOption("Later today", "In 3 hours", laterToday),
        TimePresetOption("Tomorrow morning", "Tomorrow · 8:00 AM", tomorrowMorning),
        TimePresetOption("This weekend", "Saturday · 9:00 AM", thisWeekend),
        TimePresetOption("Next week", "Monday · 8:00 AM", nextWeek)
    )
}

@Composable
fun TimePresetDialog(
    title: String,
    onDismiss: () -> Unit,
    onSelect: (TimePresetOption) -> Unit
) {
    val presets = buildTimePresets()
    val icons = listOf(
        Icons.Outlined.Schedule,
        Icons.Outlined.WbSunny,
        Icons.Outlined.Weekend,
        Icons.Outlined.Today
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEachIndexed { idx, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(option) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icons[idx % icons.size],
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(option.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                option.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun UndoSendBanner(
    pending: PendingUndoSend?,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (pending == null) return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${pending.label} in ${pending.remainingSeconds}s…",
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onUndo) {
                Text(
                    text = "UNDO",
                    color = MaterialTheme.colorScheme.inversePrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
