package `in`.billsafe.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.R

/**
 * BillSafe Design Tokens — Light Glass (Butter Yellow & Light Green)
 * Mirrored from packages/core/src/designTokens.ts
 *
 *   canvas         #FFFBEA  (page background)
 *   glow-yellow    #FFF1A8  (soft glow, top left)
 *   glow-green     #D5F2B8  (soft glow, right side)
 *   primary        #CDEB8B  (main button, selected state)
 *   secondary      #FFF3B8  (secondary button)
 *   header         #EEF7DA  (header tint)
 *   line           #DDE8C8  (dividers and borders)
 *   controlBorder  #6E825B  (interactive control border, 4.04:1 on Canvas — WCAG 1.4.11)
 *   ink            #233029  (text, dark button)
 *   ink-muted      #45544B  (secondary text)
 *
 * Status colors stay distinct from the theme and are always paired with text:
 *   active / ok    #006644 on #DCFAF0
 *   warning / soon #8A4B00 on #FFF2CC / #FFF9E6
 *   error / ended  #B3261E on #FCE8EA
 */
object BillSafeColors {
    // Core Light Glass palette
    val Canvas = Color(0xFFFFFBEA)
    val GlowYellow = Color(0xFFFFF1A8)
    val GlowGreen = Color(0xFFD5F2B8)
    val Primary = Color(0xFFCDEB8B)
    val PrimaryHover = Color(0xFFC1E278)
    val Secondary = Color(0xFFFFF3B8)
    val Header = Color(0xFFEEF7DA)
    val LineSoft = Color(0xFFDDE8C8)
    val ControlBorder = Color(0xFF6E825B)
    val LineStrong = ControlBorder
    val Ink = Color(0xFF233029)
    val InkSoft = Color(0xFF2F3E35)
    val InkMuted = Color(0xFF45544B)
    val InkSubtle = Color(0xFF45544B)
    val Line = Ink

    // Translucent surfaces (no heavy per-item blur on lists for smooth mid-range scrolling)
    val Surface = Color(0xFFFFFFFF)
    val GlassSurface = Color.White.copy(alpha = 0.62f)
    val HeaderGlass = Header.copy(alpha = 0.84f)
    val BottomBarGlass = Color.White.copy(alpha = 0.82f)
    val ListSurface = Color.White.copy(alpha = 0.92f)
    val SurfaceMuted = Color(0xFFF5F7E8)

    // Light header compatibility tokens (never white-on-light!)
    val HeaderText = Ink
    val HeaderMuted = InkMuted
    val HeaderRule = LineSoft
    val SecondaryText = Ink
    val SecondaryTint = Secondary

    // Compatibility tokens mapped cleanly to Light Glass
    val SignalCyan = Ink
    val SignalBlue = Primary
    val SignalMint = Color(0xFF006644)
    val SignalGreenRaw = Color(0xFF006644)

    // Status: Active / OK (distinct from theme)
    val Emerald = Color(0xFF006644)
    val EmeraldDeep = Color(0xFF005E22)
    val EmeraldSoft = Color(0xFFDCFAF0)
    val EmeraldBorder = Color(0xFF78B9A0)
    val EmeraldMint = Primary

    val SignalGreen = Emerald
    val SignalGreenSoft = EmeraldSoft

    // Status: Error / Ended (#B3261E per spec)
    val SignalRed = Color(0xFFB3261E)
    val SignalRedSoft = Color(0xFFFCE8EA)
    val SignalRedBorder = Color(0xFFD98A86)

    // Status: Warning / Soon / Day-300 Cutoff
    val WarningText = Color(0xFF8A4B00)
    val WarningSoft = Color(0xFFFFF2CC)
    val WarningRow = Color(0xFFFFF9E6)
    val WarningBorder = Color(0xFFC49D3D)

    // Splash / overlay / scanner utility colors
    val ScrimDark = Color(0x52233029)
    val ScrimStrong = Color(0x99233029)
    val ScanGlow = Color(0x70CDEB8B)
    val ScanBeam = Color(0xA0FFF3B8)
    val DarkChipMuted = Color(0xFFE5EAE0)

    // Legacy compatibility aliases
    val PopLime = Primary
    val PopLimeSoft = Header
    val PopButter = Secondary
    val PopButterSoft = WarningRow
    val PopCoral = SignalRed
    val PopCoralSoft = SignalRedSoft
    val PopViolet = Secondary
    val PopVioletSoft = SurfaceMuted
    val PopMint = Primary
    val PopMintSoft = EmeraldSoft
    val PopSky = Header
    val PopSkySoft = SurfaceMuted
    val PopOrange = WarningText

    val Brand50 = Header
    val Brand100 = LineSoft
    val Brand200 = Primary
    val Brand500 = ControlBorder
    val Brand600 = Ink
    val Brand700 = Ink
    val Brand800 = Header
    val Brand900 = Ink
    val Mint = Emerald
    val MintSoft = EmeraldSoft

    val TintMint = EmeraldSoft
    val TintLime = Header
    val TintCream = WarningRow
    val TintViolet = Secondary
    val TintCoral = SignalRedSoft

    val EmeraldBg = EmeraldSoft
    val EmeraldBorderLegacy = EmeraldBorder
    val EmeraldText = Emerald

    val AmberBg = WarningSoft
    val AmberBorder = WarningBorder
    val AmberText = WarningText

    val OrangeBg = WarningSoft
    val OrangeBorder = WarningBorder
    val OrangeText = WarningText

    val VioletBg = Secondary
    val VioletBorder = ControlBorder
    val VioletText = Ink

    val RoseBg = SignalRedSoft
    val RoseBorder = SignalRedBorder
    val RoseText = SignalRed

    val SlateBg = SurfaceMuted
    val SlateBorder = LineSoft
    val SlateText = InkMuted

    val DarkBorder = LineSoft
    val DarkSubtleFill = Header
}

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk_medium, weight = FontWeight.Medium),
    Font(R.font.space_grotesk_semibold, weight = FontWeight.SemiBold),
    Font(R.font.space_grotesk_bold, weight = FontWeight.Bold)
)

val NotoSansFontFamily = FontFamily(
    Font(R.font.noto_sans_regular, weight = FontWeight.Normal),
    Font(R.font.noto_sans_medium, weight = FontWeight.Medium),
    Font(R.font.noto_sans_semibold, weight = FontWeight.SemiBold),
    Font(R.font.noto_sans_bold, weight = FontWeight.Bold)
)

private val LightGlassColorScheme = lightColorScheme(
    primary = BillSafeColors.Primary,
    onPrimary = BillSafeColors.Ink,
    primaryContainer = BillSafeColors.Header,
    onPrimaryContainer = BillSafeColors.Ink,
    secondary = BillSafeColors.Secondary,
    onSecondary = BillSafeColors.Ink,
    secondaryContainer = BillSafeColors.EmeraldSoft,
    onSecondaryContainer = BillSafeColors.Emerald,
    tertiary = BillSafeColors.Header,
    onTertiary = BillSafeColors.Ink,
    tertiaryContainer = BillSafeColors.WarningSoft,
    onTertiaryContainer = BillSafeColors.WarningText,
    background = BillSafeColors.Canvas,
    onBackground = BillSafeColors.Ink,
    surface = BillSafeColors.ListSurface,
    onSurface = BillSafeColors.Ink,
    surfaceVariant = BillSafeColors.SurfaceMuted,
    onSurfaceVariant = BillSafeColors.InkMuted,
    outline = BillSafeColors.ControlBorder,
    outlineVariant = BillSafeColors.LineSoft,
    error = BillSafeColors.SignalRed,
    onError = Color.White,
    errorContainer = BillSafeColors.SignalRedSoft,
    onErrorContainer = BillSafeColors.SignalRed
)

private val LightGlassShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

private val LightGlassTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    bodySmall = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun BillSafeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightGlassColorScheme,
        typography = LightGlassTypography,
        shapes = LightGlassShapes,
        content = content
    )
}
