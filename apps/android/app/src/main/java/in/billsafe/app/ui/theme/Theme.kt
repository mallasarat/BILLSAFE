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
 * BillSafe Design Tokens — Direction A: Light 60-30-10
 * Mirrored from packages/core/src/designTokens.ts
 *
 *   60% Dominant (Neutral): #F4FAFB canvas, #FFFFFF surface, #061820 ink, #2C4A57 muted
 *   30% Secondary:          #07222E header, #005B85 readable blue, #DCF2FF tint, #CFE0E8 rule
 *   10% Raw Signal Accents: #00FFFF, #00AEFF, #00DE94, #00FF52
 *
 * WCAG AA/AAA contract:
 *   Raw neon hexes are used strictly on dark surfaces (#07222E) or as fills paired
 *   with dark ink (#061820). Derived darker hues handle text on light surfaces.
 */
object BillSafeColors {
    // 60% Dominant Neutrals
    val Canvas = Color(0xFFF4FAFB)          // Cool sunlit neutral paper
    val Surface = Color(0xFFFFFFFF)         // Pure white sheet surface
    val SurfaceMuted = Color(0xFFEBF4F7)    // Soft neutral tint
    val Ink = Color(0xFF061820)             // High-contrast ink (17.18:1 on Canvas)
    val InkSoft = Color(0xFF16323F)         // Strong secondary ink
    val InkMuted = Color(0xFF2C4A57)        // Readable metadata (8.95:1 on Canvas)
    val InkSubtle = Color(0xFF4E6A77)       // Caption grey (5.45:1 on Canvas)
    val Line = Color(0xFF07222E)            // Strong emphasis rule
    val LineSoft = Color(0xFFCFE0E8)        // Hairline divider
    val LineStrong = Color(0xFFB6CDD6)      // Firm sheet border

    // 30% Secondary Cyan-Blue Tonal Ramp
    val Header = Color(0xFF07222E)          // Deep ink header anchor
    val HeaderText = Color(0xFFFFFFFF)      // 16.44:1 on Header
    val HeaderMuted = Color(0xFFBBD8E4)     // 11.00:1 on Header
    val HeaderRule = Color(0xFF2D5566)      // Subtle divider inside header
    val SecondaryText = Color(0xFF005B85)   // 7.02:1 on Canvas, 6.42:1 on SecondaryTint
    val SecondaryTint = Color(0xFFDCF2FF)   // Soft sky tint

    // 10% Exact User Signal Accents
    val SignalCyan = Color(0xFF00FFFF)      // 13.11:1 on Header
    val SignalBlue = Color(0xFF00AEFF)      // 7.33:1 with Ink text fill
    val SignalMint = Color(0xFF00DE94)      // 10.24:1 with Ink text fill
    val SignalGreenRaw = Color(0xFF00FF52)  // 12.08:1 on Header

    // Derived readable light-mode values
    val Emerald = Color(0xFF006644)         // 6.36:1 on MintSoft
    val EmeraldDeep = Color(0xFF005E22)     // 7.29:1 on GreenSoft
    val EmeraldSoft = Color(0xFFDCFAF0)
    val EmeraldBorder = Color(0xFF9EDBC4)
    val EmeraldMint = SignalMint

    val SignalGreen = Emerald
    val SignalGreenSoft = EmeraldSoft
    val SignalRed = Color(0xFF9E1C28)       // 6.74:1 on SignalRedSoft
    val SignalRedSoft = Color(0xFFFCE8EA)
    val SignalRedBorder = Color(0xFFF2BAC0)

    val WarningText = Color(0xFF8A4B00)     // 6.10:1 on WarningSoft
    val WarningSoft = Color(0xFFFFF2CC)
    val WarningRow = Color(0xFFFFF9E6)
    val WarningBorder = Color(0xFFE5C56D)

    // Compatibility tokens mapped cleanly into Direction A Light 60-30-10
    val PopLime = SignalMint
    val PopLimeSoft = EmeraldSoft
    val PopButter = WarningSoft
    val PopButterSoft = WarningRow
    val PopCoral = SignalRed
    val PopCoralSoft = SignalRedSoft
    val PopViolet = SecondaryTint
    val PopVioletSoft = SurfaceMuted
    val PopMint = SignalMint
    val PopMintSoft = EmeraldSoft
    val PopSky = SecondaryTint
    val PopSkySoft = SurfaceMuted
    val PopOrange = WarningText

    // Brand tokens
    val Brand50 = SecondaryTint
    val Brand100 = Color(0xFFC7E8FF)
    val Brand200 = LineStrong
    val Brand500 = SignalBlue
    val Brand600 = SecondaryText
    val Brand700 = SecondaryText
    val Brand800 = Header
    val Brand900 = Ink
    val Mint = SignalMint
    val MintSoft = EmeraldSoft

    val TintMint = EmeraldSoft
    val TintLime = Color(0xFFDDFCE6)
    val TintCream = WarningRow
    val TintViolet = SecondaryTint
    val TintCoral = SignalRedSoft

    // Status tag tokens
    val EmeraldBg = SignalMint
    val EmeraldBorderLegacy = EmeraldBorder
    val EmeraldText = Ink

    val AmberBg = WarningSoft
    val AmberBorder = WarningBorder
    val AmberText = WarningText

    val OrangeBg = WarningSoft
    val OrangeBorder = WarningBorder
    val OrangeText = WarningText

    val VioletBg = SecondaryTint
    val VioletBorder = LineStrong
    val VioletText = SecondaryText

    val RoseBg = SignalRedSoft
    val RoseBorder = SignalRedBorder
    val RoseText = SignalRed

    val SlateBg = SurfaceMuted
    val SlateBorder = LineSoft
    val SlateText = InkMuted

    val DarkBorder = HeaderRule
    val DarkSubtleFill = Header
}

private val DirectionAColorScheme = lightColorScheme(
    primary = BillSafeColors.SignalBlue,
    onPrimary = BillSafeColors.Ink,
    primaryContainer = BillSafeColors.SecondaryTint,
    onPrimaryContainer = BillSafeColors.SecondaryText,
    secondary = BillSafeColors.Header,
    onSecondary = Color.White,
    secondaryContainer = BillSafeColors.EmeraldSoft,
    onSecondaryContainer = BillSafeColors.Emerald,
    tertiary = BillSafeColors.SignalMint,
    onTertiary = BillSafeColors.Ink,
    tertiaryContainer = BillSafeColors.EmeraldSoft,
    onTertiaryContainer = BillSafeColors.Emerald,
    background = BillSafeColors.Canvas,
    onBackground = BillSafeColors.Ink,
    surface = BillSafeColors.Surface,
    onSurface = BillSafeColors.Ink,
    surfaceVariant = BillSafeColors.SurfaceMuted,
    onSurfaceVariant = BillSafeColors.InkMuted,
    outline = BillSafeColors.LineStrong,
    outlineVariant = BillSafeColors.LineSoft,
    error = BillSafeColors.SignalRed,
    errorContainer = BillSafeColors.SignalRedSoft,
    onErrorContainer = BillSafeColors.SignalRed
)

private val DirectionAShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

private val DirectionATypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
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
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun BillSafeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DirectionAColorScheme,
        typography = DirectionATypography,
        shapes = DirectionAShapes,
        content = content
    )
}
