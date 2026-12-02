package dev.axkit.app.ui.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.axkit.app.R
import dev.axkit.core.Vendor

/** The official mark of the AI that wrote a turn: Claude, Codex (OpenAI), Gemini, Antigravity. */
@Composable
fun AgentLogo(vendor: Vendor, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    when (vendor) {
        // The OpenAI mark is one colour: drawn in the text colour so it shows in dark mode too.
        Vendor.Codex -> Icon(painterResource(R.drawable.logo_openai), vendor.label, modifier.size(size), tint = MaterialTheme.colorScheme.onSurface)
        Vendor.Claude -> Image(painterResource(R.drawable.logo_claude), vendor.label, modifier.size(size))
        Vendor.Gemini -> Image(painterResource(R.drawable.logo_gemini), vendor.label, modifier.size(size))
        Vendor.Agy -> Image(painterResource(R.drawable.logo_antigravity), vendor.label, modifier.size(size))
    }
}

/** The logo on a small round disc, for list rows. */
@Composable
fun AgentBadge(vendor: Vendor, size: Dp = 36.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) { AgentLogo(vendor, size * 0.56f) }
}

/** Overlapping logos of the AIs taking part in a session. */
@Composable
fun AgentStack(vendors: List<Vendor>, size: Dp = 20.dp) {
    Row {
        vendors.distinct().take(4).forEachIndexed { i, v ->
            Box(
                Modifier.offset(x = (-6 * i).dp).size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) { AgentLogo(v, size * 0.72f) }
        }
    }
}

val Vendor.tint: Color get() = when (this) {
    Vendor.Claude -> Color(0xFFD97757)
    Vendor.Codex -> Color(0xFF10A37F)
    Vendor.Gemini -> Color(0xFF4285F4)
    Vendor.Agy -> Color(0xFF4C73FA)
}
