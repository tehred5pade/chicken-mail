package com.chicken.mail.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chicken.mail.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val AppleAvatarPalette = listOf(
    Color(0xFF007AFF), // iOS Blue
    Color(0xFF5856D6), // iOS Indigo
    Color(0xFF34C759), // iOS Green
    Color(0xFFFF9500), // iOS Orange
    Color(0xFFAF52DE), // iOS Purple
    Color(0xFF30B0C7), // iOS Teal
    Color(0xFFFF2D55), // iOS Pink
    Color(0xFF8E8E93)  // iOS Gray
)

@Composable
fun ChickenLogo(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = Color(0xFFF6F4F0),
        tonalElevation = 0.dp
    ) {
        Image(
            painter = painterResource(id = R.drawable.chicken_logo),
            contentDescription = "Chicken Black Silkie Logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.padding(3.dp)
        )
    }
}

@Composable
fun SenderAvatar(
    name: String,
    size: Dp = 42.dp,
    accountDotColor: Color? = null,
    dotBorderColor: Color = MaterialTheme.colorScheme.surface,
    modifier: Modifier = Modifier
) {
    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val bgColor = AppleAvatarPalette[abs(name.hashCode()) % AppleAvatarPalette.size]

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.43f).sp
            )
        }
        if (accountDotColor != null) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(accountDotColor)
                    .border(2.dp, dotBorderColor, CircleShape)
            )
        }
    }
}

@Composable
fun AccountBadgePill(
    label: String,
    colorHex: Long,
    modifier: Modifier = Modifier
) {
    val accent = Color(colorHex)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.13f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1
            )
        }
    }
}

fun formatRelativeTimestamp(epochMs: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = epochMs }

    val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)

    return when {
        sameDay -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))
        now.get(Calendar.YEAR) == target.get(Calendar.YEAR) ->
            SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(epochMs))
        else -> SimpleDateFormat("MM/dd/yy", Locale.getDefault()).format(Date(epochMs))
    }
}

fun formatChatDateHeader(epochMs: Long): String {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = epochMs }

    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)

    return when {
        sameYear && dayDiff == 0 -> "Today"
        sameYear && dayDiff == 1 -> "Yesterday"
        sameYear -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(epochMs))
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMs))
    }
}

fun formatBubbleTime(epochMs: Long): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMs))

val AccountColorOptions = listOf(
    0xFFD93025L, // Gmail Red
    0xFF1A73E8L, // Google Blue
    0xFF188038L, // Material Green
    0xFFE37400L, // Warm Amber
    0xFF8430CEL, // Purple
    0xFF007B83L  // Teal
)
