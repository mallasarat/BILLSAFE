package `in`.billsafe.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import `in`.billsafe.app.ui.components.BillSafeMark
import `in`.billsafe.app.ui.components.PopButton
import `in`.billsafe.app.ui.theme.BillSafeColors
import `in`.billsafe.app.ui.theme.BillSafeMotion
import `in`.billsafe.app.ui.theme.BillSafeRadius
import `in`.billsafe.app.ui.theme.BillSafeSpacing
import `in`.billsafe.app.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

private data class OnboardingPageData(
    val icon: ImageVector,
    val title: String,
    val highlight: String? = null,
    val body: String,
    val dark: Boolean = false
)

private val ONBOARDING_PAGES = listOf(
    OnboardingPageData(
        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
        title = "Your home has a story. ",
        highlight = "Keep it safe.",
        body = "Save photos and PDFs privately on this phone. Works completely offline, with no account needed.",
        dark = true
    ),
    OnboardingPageData(
        icon = Icons.Rounded.Description,
        title = "Show proof in two taps",
        body = "When something breaks, open the bill, zoom in at the counter, or share a clean PDF without your price or phone number."
    ),
    OnboardingPageData(
        icon = Icons.Rounded.NotificationsActive,
        title = "Hear before cover ends",
        body = "Add return dates and warranty dates. We only ask for notification permission when you turn on a reminder."
    )
)

/**
 * At most 3 skippable first-run onboarding screens.
 * Slide 1 uses the dark editorial moodboard welcome aesthetic (Deep Charcoal + Vermilion "B").
 * Never requests OS notification permission during onboarding.
 */
@Composable
fun OnboardingScreen(
    onFinish: () -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGES.size })
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val isLast = pagerState.currentPage == ONBOARDING_PAGES.lastIndex
    val isDarkPage = ONBOARDING_PAGES[pagerState.currentPage].dark

    val bgColor by animateColorAsState(
        targetValue = if (isDarkPage) BillSafeColors.Dark else BillSafeColors.Canvas,
        animationSpec = tween(if (reducedMotion) 0 else BillSafeMotion.SCREEN_MS),
        label = "onboardBg"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TextButton(
            onClick = onFinish,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = BillSafeSpacing.md, vertical = BillSafeSpacing.sm)
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
        ) {
            Text(
                "Skip",
                style = MaterialTheme.typography.labelLarge,
                color = if (isDarkPage) BillSafeColors.MutedOnDark else BillSafeColors.InkMuted
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 64.dp, bottom = 148.dp)
        ) { index ->
            val page = ONBOARDING_PAGES[index]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = BillSafeSpacing.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = if (page.dark) Alignment.Start else Alignment.CenterHorizontally
            ) {
                if (page.dark) {
                    BillSafeMark(size = 64.dp)
                    Spacer(Modifier.height(BillSafeSpacing.lg))
                    Text(
                        text = buildAnnotatedString {
                            append(page.title)
                            page.highlight?.let {
                                withStyle(SpanStyle(color = BillSafeColors.Vermilion)) {
                                    append(it)
                                }
                            }
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = BillSafeColors.InkOnDark,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(BillSafeSpacing.md))
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = BillSafeColors.MutedOnDark
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .background(BillSafeColors.SurfaceMuted, RoundedCornerShape(BillSafeRadius.Card))
                            .border(1.dp, BillSafeColors.LineSoft, RoundedCornerShape(BillSafeRadius.Card)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = BillSafeColors.Ink,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(Modifier.height(BillSafeSpacing.lg))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = BillSafeColors.Ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(BillSafeSpacing.md))
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = BillSafeColors.InkMuted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = BillSafeSpacing.lg, vertical = BillSafeSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(ONBOARDING_PAGES.size) { i ->
                    val active = pagerState.currentPage == i
                    val color by animateColorAsState(
                        targetValue = when {
                            active && isDarkPage -> BillSafeColors.Vermilion
                            active -> BillSafeColors.Ink
                            isDarkPage -> BillSafeColors.DarkBorder
                            else -> BillSafeColors.LineSoft
                        },
                        animationSpec = tween(if (reducedMotion) 0 else BillSafeMotion.PRESS_MS),
                        label = "dotColor"
                    )
                    Box(
                        modifier = Modifier
                            .height(3.dp)
                            .width(if (active) 28.dp else 10.dp)
                            .background(color)
                    )
                }
            }
            Spacer(Modifier.height(BillSafeSpacing.lg))
            PopButton(
                onClick = {
                    if (isLast) {
                        onFinish()
                    } else {
                        scope.launch {
                            if (reducedMotion) pagerState.scrollToPage(pagerState.currentPage + 1)
                            else pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                containerColor = if (isDarkPage) BillSafeColors.Vermilion else BillSafeColors.Ink,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 15.dp)
            ) {
                Text(
                    text = if (isLast) "Get started" else "Next",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }
        }
    }
}
