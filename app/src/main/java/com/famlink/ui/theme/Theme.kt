package com.famlink.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.famlink.R

/** Design tokens from the README / mockup. Dark mode only. */
object Fam {
    val Background = Color(0xFF07090D)
    val Surface = Color(0xFF10151D)
    val SurfaceRaised = Color(0xFF161D27)
    val Bars = Color(0xFF0A0D12)
    val Border = Color(0xFF222B38)
    val BorderStrong = Color(0xFF263243)
    val Divider = Color(0xFF1A212C)
    val Dashed = Color(0xFF2A3647)
    val Grid = Color(0xFF0F141B)
    val Dots = Color(0xFF141B25)

    val Text = Color(0xFFE8EDF4)
    val TextSoft = Color(0xFFC5CDD8)
    val TextMuted = Color(0xFF8C97A8)

    val Accent = Color(0xFF4FD8EB)
    val OnAccent = Color(0xFF041014)

    val SecureBg = Color(0xFF0B1A1D)
    val SecureBorder = Color(0xFF1E3A40)
    val SecureText = Color(0xFF9FE6F0)

    val Violet = Color(0xFFA69BFF)
    val Amber = Color(0xFFFFB86B)
    val Green = Color(0xFF7CF0A8)
    val Danger = Color(0xFFFF8A8A)

    val Scrollbar = Color(0x408C97A8) // translucent text-muted

    /** Per-contact accent: ring, fill and initials colours. Index = Avatar.color. */
    data class AvatarPalette(val ring: Color, val fill: Color, val text: Color)
    val avatarPalettes = listOf(
        AvatarPalette(Accent, SecureBg, SecureText),
        AvatarPalette(Violet, Color(0xFF1B1830), Color(0xFFC9C2FF)),
        AvatarPalette(Amber, Color(0xFF2A1F14), Color(0xFFFFD3A3)),
        AvatarPalette(Green, Color(0xFF14241B), Color(0xFFB5F7CD)),
    )
    fun palette(index: Int) = avatarPalettes[index.coerceIn(0, avatarPalettes.lastIndex)]
}

// Bundled variable fonts (Google Fonts, OFL). Each weight = the same file with a different "wght" axis.
@OptIn(ExperimentalTextApi::class)
private fun vf(res: Int, weight: Int) = Font(
    res,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val SpaceGrotesk = FontFamily(vf(R.font.space_grotesk, 500), vf(R.font.space_grotesk, 700))
val Inter = FontFamily(vf(R.font.inter, 400), vf(R.font.inter, 500), vf(R.font.inter, 600), vf(R.font.inter, 700))
val JetBrainsMono = FontFamily(vf(R.font.jetbrains_mono, 500))

object FamType {
    val Display = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-0.02).em, color = Fam.Text)
    val Title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Fam.Text)
    val Heading = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Fam.Text)
    val Body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp, color = Fam.Text)
    val BodyStrong = Body.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    val Small = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 19.sp, color = Fam.TextMuted)
    val Button = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    val Mono = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.06.em, color = Fam.TextMuted)
    val MonoLabel = Mono.copy(fontSize = 12.sp, letterSpacing = 0.18.em)
}

@Composable
fun FamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Fam.Accent,
            onPrimary = Fam.OnAccent,
            background = Fam.Background,
            onBackground = Fam.Text,
            surface = Fam.Surface,
            onSurface = Fam.Text,
            surfaceVariant = Fam.SurfaceRaised,
            onSurfaceVariant = Fam.TextMuted,
            outline = Fam.Border,
            error = Fam.Danger,
        ),
        typography = MaterialTheme.typography.copy(
            bodyLarge = FamType.Body,
            bodyMedium = FamType.Body,
            labelLarge = FamType.Button,
        ),
        content = content,
    )
}
