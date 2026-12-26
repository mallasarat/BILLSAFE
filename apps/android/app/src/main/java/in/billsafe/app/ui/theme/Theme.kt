package `in`.billsafe.app.ui.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.billsafe.app.R

/**
 * BillSafe Design System — calm, warm, proof-first.
 *
 * Palette:
 *   canvas         #FFFBEA
 *   surface        #FFFFFF
 *   primary        #CDEB8B  (ink #233029 text — 10.4:1 contrast)
 *   secondary      #FFF3B8  (soft yellow; ink #233029 text — 12.3:1 contrast)
 *   ink            #233029
 *   muted          #45544B
 *
 * Status colors are separate from chrome and ALWAYS paired with an icon + label:
 *   active / ok    #006644 on #DCFAF0
 *   ending soon    #8A4B00 on #FFF2CC
 *   ended / overdue#B3261E on #FCE8EA
 *   needs details  #45544B on #F0F2E9
 */
object BillSafeColors {
    // Core palette
    val Canvas = Color(0xFFFFFBEA)
    val GlowYellow = Color(0xFFFFF1A8)
    val GlowGreen = Color(0xFFD5F2B8)
    val Primary = Color(0xFFCDEB8B)
    val PrimaryHover = Color(0xFFC1E278)
    val Secondary = Color(0xFFFFF3B8)
    val Header = Color(0xFFEEF7DA)
    val LineSoft = Color(0xFFE5E9D6)
    val ControlBorder = Color(0xFF6E825B)
    val LineStrong = ControlBorder
    val Ink = Color(0xFF233029)
    val InkSoft = Color(0xFF2F3E35)
    val InkMuted = Color(0xFF45544B)
    val InkSubtle = Color(0xFF45544B)
    val Line = LineSoft

    // Surfaces (white cards on warm canvas; zero heavy list blur)
    val Surface = Color(0xFFFFFFFF)
    val GlassSurface = Color(0xFFFFFFFF)
    val HeaderGlass = Color(0xF5FFFBEA)
    val BottomBarGlass = Color(0xFAFFFFFF)
    val ListSurface = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFF3F5EA)

    // Shadow tints (soft warm depth)
    val ShadowAmbient = Color(0x14233029)
    val ShadowSpot = Color(0x12233029)

    // Header / compatibility tokens
    val HeaderText = Ink
    val HeaderMuted = InkMuted
    val HeaderRule = LineSoft
    val SecondaryText = Ink
    val SecondaryTint = Secondary

    val SignalCyan = Ink
    val SignalBlue = Primary
    val SignalMint = Color(0xFF006644)
    val SignalGreenRaw = Color(0xFF006644)

    // Status: Active / OK
    val Emerald = Color(0xFF006644)
    val EmeraldDeep = Color(0xFF005237)
    val EmeraldSoft = Color(0xFFDCFAF0)
    val EmeraldBorder = Color(0xFF8EC5AF)
    val EmeraldMint = Primary

    val SignalGreen = Emerald
    val SignalGreenSoft = EmeraldSoft

    // Status: Ended / Overdue
    val SignalRed = Color(0xFFB3261E)
    val SignalRedSoft = Color(0xFFFCE8EA)
    val SignalRedBorder = Color(0xFFDF9B97)

    // Status: Ending soon / Attention
    val WarningText = Color(0xFF8A4B00)
    val WarningSoft = Color(0xFFFFF2CC)
    val WarningRow = Color(0xFFFFF9E6)
    val WarningBorder = Color(0xFFC9A64D)

    // Status: Needs details / Unknown
    val UnknownText = InkMuted
    val UnknownSoft = Color(0xFFF0F2E9)
    val UnknownBorder = Color(0xFFB9C2AE)

    // Overlay / scanner utility colors
    val ScrimDark = Color(0x52233029)
    val ScrimStrong = Color(0x99233029)
    val ScanGlow = Color(0x70CDEB8B)
    val ScanBeam = Color(0xA0FFF3B8)
    val DarkChipMuted = Color(0xFFE5EAE0)

    // Legacy compatibility aliases (kept until Stage 2 & 3 migrate remaining screens)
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

    val SlateBg = UnknownSoft
    val SlateBorder = UnknownBorder
    val SlateText = UnknownText

    val DarkBorder = LineSoft
    val DarkSubtleFill = Header
}

/** Strict 8dp spacing grid. */
object BillSafeSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

/** Unified corner radii (20dp card radius per spec). */
object BillSafeRadius {
    val Card = 20.dp
    val Control = 14.dp
    val Thumb = 12.dp
    val Pill = 999.dp
}

/** Unified motion durations (respect system reduced-motion setting). */
object BillSafeMotion {
    const val PRESS_MS = 100
    const val SCREEN_MS = 220
    const val CONFIRM_MS = 320
}

/**
 * Reads Android's system animator duration scale so all motion respects
 * Settings → Accessibility → Remove animations (reduced motion).
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        scale == 0f
    }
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

private val BillSafeColorScheme = lightColorScheme(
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
    surface = BillSafeColors.Surface,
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

private val BillSafeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Exact 28 / 22 / 16 / 14 / 12 type scale:
 * - Space Grotesk for headings and amounts (tabular numerals)
 * - Noto Sans for body, labels, controls, and Indic script fallback
 */
private val BillSafeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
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
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    titleSmall = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Normal,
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
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    )
)

@Composable
fun BillSafeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BillSafeColorScheme,
        typography = BillSafeTypography,
        shapes = BillSafeShapes,
        content = content
    )
}
