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
 * BillSafe Design System — Japanese-Swiss Editorial
 * Mirrored 1:1 from packages/core/src/designTokens.ts.
 *
 * Palette:
 *   Deep Charcoal     #171614  (primary dark surfaces & typography)
 *   Warm Paper        #F3F1EB  (global canvas)
 *   Vermilion Orange  #F4512A  (primary brand accent — used intentionally)
 *   Vermilion Text    #B83214  (accessible vermilion text on light paper)
 *   Soft White        #FCFBF8  (cards, sheets, forms)
 *   Warm Grey         #D9D6CE  (hairline borders & dividers)
 *   Muted Stone       #8D8981  (decorative muted; #5E5A53 for readable small text)
 *   Amber             #8A5610  (approaching deadlines on #FAF1DF)
 *
 * Strictly zero green brand/action color, zero heavy shadows, zero glassmorphism.
 */
object BillSafeColors {
    // Core Japanese-Swiss Editorial palette
    val Canvas = Color(0xFFF3F1EB)
    val GlowYellow = Canvas
    val GlowGreen = Canvas
    val Dark = Color(0xFF171614)
    val DarkElevated = Color(0xFF22201D)
    val DarkBorder = Color(0xFF35322D)
    val InkOnDark = Color(0xFFFCFBF8)
    val MutedOnDark = Color(0xFFB7B2A8)

    val Primary = Color(0xFF171614)
    val PrimaryHover = Color(0xFF2B2926)
    val Accent = Color(0xFFF4512A)
    val AccentHover = Color(0xFFDF411C)
    val Secondary = Color(0xFFE9E6DE)
    val Stone = Color(0xFFD9D6CE)
    val WarmGrey = Color(0xFF8D8981)
    val Header = Color(0xFFF3F1EB)
    val LineSoft = Color(0xFFD9D6CE)
    val ControlBorder = Color(0xFF6E6961)
    val LineStrong = Color(0xFFB7B2A8)
    val Ink = Color(0xFF171614)
    val InkSoft = Color(0xFF2B2926)
    val InkMuted = Color(0xFF5E5A53)
    val InkSubtle = Color(0xFF6E6961)
    val Line = LineSoft

    // Flat Soft White paper surfaces
    val Surface = Color(0xFFFCFBF8)
    val GlassSurface = Color(0xFFFCFBF8)
    val HeaderGlass = Color(0xFFF3F1EB)
    val BottomBarGlass = Color(0xFFFCFBF8)
    val ListSurface = Color(0xFFFCFBF8)
    val SurfaceMuted = Color(0xFFE9E6DE)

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

    // Status: Active / Verified (Deep Charcoal on soft stone — zero green)
    val Emerald = Color(0xFF171614)
    val EmeraldDeep = Color(0xFF171614)
    val EmeraldSoft = Color(0xFFECEAE3)
    val EmeraldBorder = Color(0xFFB7B2A8)
    val EmeraldMint = Color(0xFFD9D6CE)

    val SignalGreen = Emerald
    val SignalGreenSoft = EmeraldSoft

    // Status: Intentional Accent / Urgent / Expired / Error (Vermilion)
    val Vermilion = Color(0xFFF4512A)
    val SignalRed = Color(0xFFB83214)
    val SignalRedSoft = Color(0xFFFCEBE6)
    val SignalRedBorder = Color(0xFFE6A796)

    // Status: Approaching deadlines (Amber)
    val WarningText = Color(0xFF8A5610)
    val WarningSoft = Color(0xFFFAF1DF)
    val WarningRow = Color(0xFFFBF6EC)
    val WarningBorder = Color(0xFFD6B77D)

    // Status: Needs details / Unknown
    val UnknownText = InkMuted
    val UnknownSoft = Color(0xFFE9E6DE)
    val UnknownBorder = Color(0xFFC5BEB2)

    // Overlay / scanner utility colors
    val ScrimDark = Color(0x52171614)
    val ScrimStrong = Color(0x99171614)
    val ScanGlow = Color(0x66F4512A)
    val ScanBeam = Color(0x99D9D6CE)
    val DarkChipMuted = Color(0xFFE6E3DC)

    // Compatibility aliases mapped strictly to Japanese-Swiss Editorial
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

/** Premium minimalism: small tags, tactile controls and soft bento surfaces. */
object BillSafeRadius {
    val Tag = 4.dp
    val Control = 12.dp
    val Card = 18.dp
    val Thumb = 10.dp
    val Pill = 8.dp
}

/** Unified calm editorial motion durations (respect system reduced-motion setting). */
object BillSafeMotion {
    const val PRESS_MS = 140
    const val SCREEN_MS = 220
    const val CONFIRM_MS = 260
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
    error = BillSafeColors.SignalRed,
    onError = Color.White,
    errorContainer = BillSafeColors.SignalRedSoft,
    onErrorContainer = BillSafeColors.SignalRed
)

private val BillSafeShapes = Shapes(
    extraSmall = RoundedCornerShape(BillSafeRadius.Tag),
    small = RoundedCornerShape(BillSafeRadius.Pill),
    medium = RoundedCornerShape(BillSafeRadius.Control),
    large = RoundedCornerShape(BillSafeRadius.Card),
    extraLarge = RoundedCornerShape(24.dp)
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

