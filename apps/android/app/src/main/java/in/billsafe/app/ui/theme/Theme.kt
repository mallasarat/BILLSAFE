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
 * BillSafe Design System — Japanese Minimalism × Swiss International Style
 * Mirrored 1:1 from packages/core/src/designTokens.ts.
 *
 * Palette:
 *   Warm Paper      #F4F1EA  (global canvas)
 *   Paper White     #FFFFFF  (cards, sheets, forms)
 *   Ink Charcoal    #292929  (primary text & primary actions)
 *   Stone Beige     #D5C9B9  (supporting accents & dividers)
 *   Warm Grey       #A7A39A  (secondary chrome)
 *   Muted Vermilion #B64B3C  (important alerts & urgent indicators)
 *   Amber           #84550E  (approaching deadlines on #F7F0E1)
 *
 * Zero green brand/action color. Restrained geometric corners (2dp tags, 4dp controls, 6dp cards).
 */
object BillSafeColors {
    // Core Japanese-Swiss palette
    val Canvas = Color(0xFFF4F1EA)
    val GlowYellow = Canvas
    val GlowGreen = Canvas
    val Primary = Color(0xFF292929)
    val PrimaryHover = Color(0xFF1C1C1C)
    val Secondary = Color(0xFFEDE8DF)
    val Stone = Color(0xFFD5C9B9)
    val WarmGrey = Color(0xFFA7A39A)
    val Header = Color(0xFFF4F1EA)
    val LineSoft = Color(0xFFDDD5C9)
    val ControlBorder = Color(0xFF6F6A62)
    val LineStrong = WarmGrey
    val Ink = Color(0xFF292929)
    val InkSoft = Color(0xFF3A3733)
    val InkMuted = Color(0xFF5B564F)
    val InkSubtle = Color(0xFF6F6A62)
    val Line = LineSoft

    // Flat paper surfaces (no glassmorphism, no heavy shadows)
    val Surface = Color(0xFFFFFFFF)
    val GlassSurface = Color(0xFFFFFFFF)
    val HeaderGlass = Color(0xFFF4F1EA)
    val BottomBarGlass = Color(0xFFFFFFFF)
    val ListSurface = Color(0xFFFFFFFF)
    val SurfaceMuted = Color(0xFFEDE8DF)

    val ShadowAmbient = Color(0x00000000)
    val ShadowSpot = Color(0x00000000)

    // Header / compatibility tokens
    val HeaderText = Ink
    val HeaderMuted = InkMuted
    val HeaderRule = LineSoft
    val SecondaryText = Ink
    val SecondaryTint = Secondary

    val SignalCyan = Ink
    val SignalBlue = Ink
    val SignalMint = Ink
    val SignalGreenRaw = Ink

    // Status: Active / Verified (Ink Charcoal on warm stone — zero green)
    val Emerald = Color(0xFF292929)
    val EmeraldDeep = Color(0xFF1C1C1C)
    val EmeraldSoft = Color(0xFFEAE5DC)
    val EmeraldBorder = Color(0xFFB8AE9F)
    val EmeraldMint = Color(0xFFD5C9B9)

    val SignalGreen = Emerald
    val SignalGreenSoft = EmeraldSoft

    // Status: Alerts / Expired / Overdue (Muted Vermilion)
    val Vermilion = Color(0xFFB64B3C)
    val SignalRed = Color(0xFF963A2E)
    val SignalRedSoft = Color(0xFFF8ECEA)
    val SignalRedBorder = Color(0xFFD7A79F)

    // Status: Approaching deadlines (Amber)
    val WarningText = Color(0xFF84550E)
    val WarningSoft = Color(0xFFF7F0E1)
    val WarningRow = Color(0xFFFBF7EE)
    val WarningBorder = Color(0xFFD4B47A)

    // Status: Needs details / Unknown
    val UnknownText = InkMuted
    val UnknownSoft = Color(0xFFEDE8DF)
    val UnknownBorder = Color(0xFFC5BEB2)

    // Overlay / scanner utility colors
    val ScrimDark = Color(0x52292929)
    val ScrimStrong = Color(0x99292929)
    val ScanGlow = Color(0x66B64B3C)
    val ScanBeam = Color(0x99D5C9B9)
    val DarkChipMuted = Color(0xFFE5DFD5)

    // Compatibility aliases mapped strictly to Japanese-Swiss palette
    val PopLime = Secondary
    val PopLimeSoft = SurfaceMuted
    val PopButter = Secondary
    val PopButterSoft = WarningRow
    val PopCoral = Vermilion
    val PopCoralSoft = SignalRedSoft
    val PopViolet = Secondary
    val PopVioletSoft = SurfaceMuted
    val PopMint = Secondary
    val PopMintSoft = EmeraldSoft
    val PopSky = SurfaceMuted
    val PopSkySoft = SurfaceMuted
    val PopOrange = WarningText

    val Brand50 = Canvas
    val Brand100 = SurfaceMuted
    val Brand200 = Stone
    val Brand500 = ControlBorder
    val Brand600 = Ink
    val Brand700 = Ink
    val Brand800 = SurfaceMuted
    val Brand900 = Ink
    val Mint = Ink
    val MintSoft = EmeraldSoft

    val TintMint = EmeraldSoft
    val TintLime = SurfaceMuted
    val TintCream = WarningRow
    val TintViolet = SurfaceMuted
    val TintCoral = SignalRedSoft

    val EmeraldBg = EmeraldSoft
    val EmeraldBorderLegacy = EmeraldBorder
    val EmeraldText = Ink

    val AmberBg = WarningSoft
    val AmberBorder = WarningBorder
    val AmberText = WarningText

    val OrangeBg = WarningSoft
    val OrangeBorder = WarningBorder
    val OrangeText = WarningText

    val VioletBg = Secondary
    val VioletBorder = LineSoft
    val VioletText = Ink

    val RoseBg = SignalRedSoft
    val RoseBorder = SignalRedBorder
    val RoseText = SignalRed

    val SlateBg = UnknownSoft
    val SlateBorder = UnknownBorder
    val SlateText = UnknownText

    val DarkBorder = LineSoft
    val DarkSubtleFill = SurfaceMuted
}

/** Strict 8dp spacing grid. */
object BillSafeSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

/** Restrained Swiss geometric radii (2dp tags, 4dp controls, 6dp cards). */
object BillSafeRadius {
    val Tag = 2.dp
    val Control = 4.dp
    val Card = 6.dp
    val Thumb = 4.dp
    val Pill = 2.dp
}

/** Unified calm motion durations (respect system reduced-motion setting). */
object BillSafeMotion {
    const val PRESS_MS = 100
    const val SCREEN_MS = 200
    const val CONFIRM_MS = 240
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
    onPrimary = Color.White,
    primaryContainer = BillSafeColors.SurfaceMuted,
    onPrimaryContainer = BillSafeColors.Ink,
    secondary = BillSafeColors.Secondary,
    onSecondary = BillSafeColors.Ink,
    secondaryContainer = BillSafeColors.EmeraldSoft,
    onSecondaryContainer = BillSafeColors.Ink,
    tertiary = BillSafeColors.Stone,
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
    error = BillSafeColors.Vermilion,
    onError = Color.White,
    errorContainer = BillSafeColors.SignalRedSoft,
    onErrorContainer = BillSafeColors.SignalRed
)

private val BillSafeShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(6.dp)
)

/**
 * Swiss typographic scale:
 * - Space Grotesk for display headings and amounts (tabular numerals)
 * - Noto Sans for body, labels, controls, and Indic script fallback
 */
private val BillSafeTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 15.sp,
        lineHeight = 21.sp,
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
        fontSize = 15.sp,
        lineHeight = 23.sp,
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
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NotoSansFontFamily,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp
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
