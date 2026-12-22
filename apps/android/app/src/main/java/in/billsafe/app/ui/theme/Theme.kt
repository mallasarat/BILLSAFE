package `in`.billsafe.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Minimalist Swiss — Clean Light-Only Editorial System.
 *
 * Gallery alabaster canvas, whisper-thin 1.dp hairlines, strict typographic hierarchy,
 * tabular numerals, monospaced index labels, carbon black ink, restrained Swiss Red
 * signal accent, and calm emerald verification tone. Zero hard shadows or loud fills.
 */
object BillSafeColors {
    // Core Swiss Gallery Canvas & Carbon Ink
    val Canvas = Color(0xFFF8F8F6)          // Quiet alabaster paper
    val Surface = Color(0xFFFFFFFF)         // Pure white elevated/input surface
    val SurfaceMuted = Color(0xFFF0F0EC)    // Subtle neutral stone tint
    val Ink = Color(0xFF111111)             // Precision carbon black
    val InkSoft = Color(0xFF2C2C2A)         // Strong secondary ink
    val InkMuted = Color(0xFF666662)        // Swiss neutral grey metadata
    val InkSubtle = Color(0xFF94948E)       // Quiet caption grey
    val Line = Color(0xFF111111)            // Strong emphasis rule (used sparingly)
    val LineSoft = Color(0xFFE2E2DC)        // Default whisper-thin 1.dp hairline
    val LineStrong = Color(0xFFC8C8C0)      // Slightly firmer hairline

    // Restrained Accents
    val Emerald = Color(0xFF047857)         // Verified / active warranty
    val EmeraldDeep = Color(0xFF065F46)
    val EmeraldSoft = Color(0xFFEBF5F1)
    val EmeraldBorder = Color(0xFFBBDCD0)
    val EmeraldMint = Color(0xFF059669)

    val SignalGreen = Color(0xFF047857)
    val SignalGreenSoft = Color(0xFFEBF5F1)
    val SignalRed = Color(0xFFDC2626)       // Swiss Signal Red (sparingly used)
    val SignalRedSoft = Color(0xFFFEF2F2)
    val SignalRedBorder = Color(0xFFFECACA)

    val WarningText = Color(0xFF9A3412)
    val WarningSoft = Color(0xFFFFF7ED)
    val WarningBorder = Color(0xFFFED7AA)

    // Neutralized compatibility tokens (zero Neo-Brutalist Pop fills)
    val PopLime = Color(0xFFEEEEEA)
    val PopLimeSoft = Color(0xFFF4F4F1)
    val PopButter = Color(0xFFF2F1EC)
    val PopButterSoft = Color(0xFFF7F7F4)
    val PopCoral = SignalRed
    val PopCoralSoft = SignalRedSoft
    val PopViolet = Color(0xFFEEEEEC)
    val PopVioletSoft = Color(0xFFF5F5F2)
    val PopMint = EmeraldSoft
    val PopMintSoft = Color(0xFFF1F8F5)
    val PopSky = Color(0xFFEAF1F6)
    val PopSkySoft = Color(0xFFF3F7FA)
    val PopOrange = Color(0xFFB45309)

    // Brand tokens
    val Brand50 = EmeraldSoft
    val Brand100 = Color(0xFFD5EDE4)
    val Brand200 = EmeraldBorder
    val Brand500 = EmeraldMint
    val Brand600 = Emerald
    val Brand700 = EmeraldDeep
    val Brand800 = Ink
    val Brand900 = Ink
    val Mint = EmeraldMint
    val MintSoft = EmeraldSoft

    val TintMint = EmeraldSoft
    val TintLime = SurfaceMuted
    val TintCream = SurfaceMuted
    val TintViolet = SurfaceMuted
    val TintCoral = SignalRedSoft

    // Status tag tokens (clean hairline-framed quiet tags)
    val EmeraldBg = EmeraldSoft
    val EmeraldBorderLegacy = EmeraldBorder
    val EmeraldText = EmeraldDeep

    val AmberBg = WarningSoft
    val AmberBorder = WarningBorder
    val AmberText = WarningText

    val OrangeBg = WarningSoft
    val OrangeBorder = WarningBorder
    val OrangeText = WarningText

    val VioletBg = SurfaceMuted
    val VioletBorder = LineSoft
    val VioletText = InkSoft

    val RoseBg = SignalRedSoft
    val RoseBorder = SignalRedBorder
    val RoseText = SignalRed

    val SlateBg = SurfaceMuted
    val SlateBorder = LineSoft
    val SlateText = InkMuted

    // Light-safe aliases (never dark surfaces)
    val DarkBorder = LineSoft
    val DarkSubtleFill = Surface
}

private val MinimalistSwissColorScheme = lightColorScheme(
    primary = BillSafeColors.Ink,
    onPrimary = Color.White,
    primaryContainer = BillSafeColors.SurfaceMuted,
    onPrimaryContainer = BillSafeColors.Ink,
    secondary = BillSafeColors.SignalRed,
    onSecondary = Color.White,
    secondaryContainer = BillSafeColors.SignalRedSoft,
    onSecondaryContainer = BillSafeColors.SignalRed,
    tertiary = BillSafeColors.Emerald,
    onTertiary = Color.White,
    tertiaryContainer = BillSafeColors.EmeraldSoft,
    onTertiaryContainer = BillSafeColors.EmeraldDeep,
    background = BillSafeColors.Canvas,
    onBackground = BillSafeColors.Ink,
    surface = BillSafeColors.Surface,
    onSurface = BillSafeColors.Ink,
    surfaceVariant = BillSafeColors.SurfaceMuted,
    onSurfaceVariant = BillSafeColors.InkMuted,
    outline = BillSafeColors.LineSoft,
    outlineVariant = BillSafeColors.LineSoft,
    error = BillSafeColors.SignalRed,
    errorContainer = BillSafeColors.SignalRedSoft,
    onErrorContainer = BillSafeColors.SignalRed
)

private val MinimalistSwissShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(4.dp),
    extraLarge = RoundedCornerShape(6.dp)
)

private val MinimalistSwissTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 40.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1.6).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.9).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 22.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 18.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.7.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun BillSafeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MinimalistSwissColorScheme,
        typography = MinimalistSwissTypography,
        shapes = MinimalistSwissShapes,
        content = content
    )
}
