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
 * BillSafe Design Tokens — Clean Warm Glass (zero green tint)
 * Mirrored from packages/core/src/designTokens.ts
 *
 *   canvas         #FAF8F2  (page background)
 *   glow-yellow    #FFF2C2  (soft warm sunlight glow)
 *   glow-pearl     #F2ECE0  (soft warm pearl glow)
 *   primary        #FFE58F  (main button, selected state; 13.2:1 with Ink)
 *   secondary      #F5F1E6  (secondary button)
 *   header         #FFFFFF  (clean frosted surface base)
 *   lineSoft       #E7E3D8  (dividers and borders)
 *   controlBorder  #858074  (interactive control border, 3.70:1 on Canvas — WCAG 1.4.11)
 *   ink            #1D2622  (text, dark button)
 *   ink-muted      #525C57  (secondary text)
 *
 * Status colors stay distinct from the theme and are always paired with text:
 *   active / ok    #006644 on #DCFAF0
 *   warning / soon #8A4B00 on #FFF2CC / #FFF9E6
 *   error / ended  #B3261E on #FCE8EA
 */
object BillSafeColors {
    // Core Clean Warm Glass palette (zero green tint)
    val Canvas = Color(0xFFFAF8F2)
    val GlowYellow = Color(0xFFFFF2C2)
    val GlowGreen = Color(0xFFF2ECE0) // warm pearl glow (name kept for compat)
    val Primary = Color(0xFFFFE58F) // sunlit butter accent (13.2:1 with Ink)
    val PrimaryHover = Color(0xFFFFDC6E)
    val Secondary = Color(0xFFF5F1E6) // soft neutral cream
    val Header = Color(0xFFFFFFFF)
    val LineSoft = Color(0xFFE7E3D8)
    val ControlBorder = Color(0xFF858074) // 3.70:1 on Canvas — WCAG 1.4.11
    val LineStrong = ControlBorder
    val Ink = Color(0xFF1D2622)
    val InkSoft = Color(0xFF2B3530)
    val InkMuted = Color(0xFF525C57)
    val InkSubtle = Color(0xFF525C57)
    val Line = Ink

    // Frosted white translucent surfaces (clean edges, no heavy per-row blur)
    val Surface = Color(0xFFFFFFFF)
    val GlassSurface = Color.White.copy(alpha = 0.88f)
    val HeaderGlass = Color.White.copy(alpha = 0.88f)
    val BottomBarGlass = Color.White.copy(alpha = 0.90f)
    val ListSurface = Color.White.copy(alpha = 0.95f)
    val SurfaceMuted = Color(0xFFF5F2EB)

    // Light header compatibility tokens (never white-on-light!)
    val HeaderText = Ink
    val HeaderMuted = InkMuted
    val HeaderRule = LineSoft
    val SecondaryText = Ink
    val SecondaryTint = Secondary

    // Compatibility tokens mapped cleanly to Warm Glass
    val SignalCyan = Ink
    val SignalBlue = Primary
    val SignalMint = Color(0xFF046C4E)
    val SignalGreenRaw = Color(0xFF046C4E)

    // Status: Active / OK (distinct from theme)
    val Emerald = Color(0xFF046C4E)
    val EmeraldDeep = Color(0xFF03543D)
    val EmeraldSoft = Color(0xFFE6F7F1)
    val EmeraldBorder = Color(0xFF9AD5C0)
    val EmeraldMint = Primary

    val SignalGreen = Emerald
    val SignalGreenSoft = EmeraldSoft

    // Status: Error / Ended (#B3261E)
    val SignalRed = Color(0xFFB3261E)
    val SignalRedSoft = Color(0xFFFCEBEA)
    val SignalRedBorder = Color(0xFFDFA19D)

    // Status: Warning / Soon / Day-300 Cutoff
    val WarningText = Color(0xFF8A4B00)
    val WarningSoft = Color(0xFFFFF3D6)
    val WarningRow = Color(0xFFFFF9EC)
    val WarningBorder = Color(0xFFD9B45A)

    // Splash / overlay / scanner utility colors
    val ScrimDark = Color(0x521D2622)
    val ScrimStrong = Color(0x991D2622)
    val ScanGlow = Color(0x70FFE58F)
    val ScanBeam = Color(0xA0FFF9EC)
    val DarkChipMuted = Color(0xFFECE9E2)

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
