package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ExecutionStatus
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalBorder

@Composable
fun CyberPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = TacticalBorder,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    showCornerTicks: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val tickColor = if (borderColor == TacticalBorder) NeonGreen.copy(alpha = 0.55f) else borderColor
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (showCornerTicks) {
                    Modifier.drawBehind {
                        val len = 10.dp.toPx()
                        val stroke = 1.5.dp.toPx()
                        // Top-left tick
                        drawLine(tickColor, Offset(0f, 0f), Offset(len, 0f), stroke)
                        drawLine(tickColor, Offset(0f, 0f), Offset(0f, len), stroke)
                        // Top-right tick
                        drawLine(tickColor, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke)
                        drawLine(tickColor, Offset(size.width, 0f), Offset(size.width, len), stroke)
                        // Bottom-left tick
                        drawLine(tickColor, Offset(0f, size.height), Offset(len, size.height), stroke)
                        drawLine(tickColor, Offset(0f, size.height), Offset(0f, size.height - len), stroke)
                        // Bottom-right tick
                        drawLine(tickColor, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke)
                        drawLine(tickColor, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke)
                    }
                } else Modifier
            ),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    status: ExecutionStatus,
    masterEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val targetColor = when (status) {
        ExecutionStatus.RUNNING -> NeonGreen
        ExecutionStatus.COMPLETED -> CyberTeal
        ExecutionStatus.ERROR -> AlertCrimson
        ExecutionStatus.STOPPED -> if (masterEnabled) MaterialTheme.colorScheme.onSurfaceVariant else SignalAmber
    }
    val dotColor by animateColorAsState(targetValue = targetColor, label = "status_color")
    val pulseTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(dotColor.copy(alpha = 0.12f))
            .border(1.dp, dotColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .alpha(if (status == ExecutionStatus.RUNNING) pulseAlpha else 1f)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (status == ExecutionStatus.STOPPED && !masterEnabled) "OFFLINE" else status.label,
            style = MaterialTheme.typography.labelMedium,
            color = dotColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun SignalBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = 14.dp)
                    .background(NeonGreen, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        trailing?.invoke()
    }
}
