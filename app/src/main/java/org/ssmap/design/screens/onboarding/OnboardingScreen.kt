package org.ssmap.design.screens.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.ssmap.R
import org.ssmap.Sport
import org.ssmap.design.components.PrimaryButton
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.screens.profile.LanguageRow
import org.ssmap.design.theme.Spacing

@Composable
internal fun OnboardingScreen(
    initialPage: Int, sports: List<Sport>, review: Boolean,
    onPage: (Int) -> Unit, toggle: (Sport) -> Unit, play: () -> Unit,
    busy: Boolean, message: String?, restore: () -> Unit, strava: () -> Unit,
    finish: () -> Unit,
) {
    val pager = rememberPagerState(initialPage) { 4 }
    val scope = rememberCoroutineScope()
    val page = pager.currentPage
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(pager.settledPage) { onPage(pager.settledPage) }
    fun move(target: Int) {
        if (!busy && !pager.isScrollInProgress) scope.launch {
            pager.animateScrollToPage(target, animationSpec = tween(250))
        }
    }
    BackHandler(page > 0 || busy) { move(page - 1) }
    Column(Modifier.fillMaxSize().background(colors.background).navigationBarsPadding().displayCutoutPadding()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val hero = (maxHeight * 0.58f).coerceIn(210.dp, 410.dp)
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !busy,
                verticalAlignment = Alignment.Top) { index ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    if (index == 1 || index == 3) Spacer(Modifier.statusBarsPadding().height(60.dp))
                    when (index) {
                        0 -> WelcomePage(hero)
                        1 -> SportSelectionPage(sports, review, toggle)
                        2 -> DiscoveryPage(hero, play)
                        3 -> HistoryPage(hero * 0.49f, busy, message, restore, strava)
                    }
                    Spacer(Modifier.height(Spacing.gap))
                }
            }
            Row(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = Spacing.panel),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (page == 0) LanguageRow { label, choose ->
                    OutlinedButton(choose, colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.surface, contentColor = colors.onSurface),
                        contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(painterResource(R.drawable.ic_intro_globe), null, Modifier.size(18.dp))
                        Text(label, Modifier.padding(horizontal = 6.dp))
                        Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp).rotate(90f))
                    }
                } else IconButton({ move(page - 1) }, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.intro_back),
                        tint = if (page == 2) Color.White else colors.onBackground)
                }
                if (page != 3) TextButton(finish, enabled = !busy) {
                    Text(stringResource(R.string.intro_skip), color = if (page == 1) colors.onBackground else Color.White,
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        val step = stringResource(R.string.intro_step, page + 1)
        Row(Modifier.align(Alignment.CenterHorizontally).padding(vertical = Spacing.panel)
            .semantics { contentDescription = step; liveRegion = LiveRegionMode.Polite },
            horizontalArrangement = Arrangement.spacedBy(Spacing.gap)) {
            repeat(4) {
                val color by animateColorAsState(if (page == it) colors.primary else colors.outlineVariant,
                    tween(180), label = "step")
                Box(Modifier.size(10.dp).background(color, CircleShape))
            }
        }
        PrimaryButton({ if (page == 3) finish() else move(page + 1) },
            Modifier.fillMaxWidth().padding(Spacing.page), enabled = !busy) {
            Text(stringResource(when (page) {
                0 -> R.string.intro_begin
                3 -> R.string.intro_finish
                else -> R.string.intro_next
            }), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun IntroHeading(title: Int) {
    Text(stringResource(title), Modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
}

@Composable
internal fun MapHeader(height: Dp, image: Int, content: @Composable BoxScope.() -> Unit) {
    val background = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth().height(height)) {
        Image(painterResource(image), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.56f), 0.3f to Color.Transparent,
            0.65f to Color.Transparent, 1f to background)))
        content()
    }
}

@Composable
internal fun IntroLine(icon: Int, label: Int, detail: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.page)) {
        Icon(painterResource(icon), null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium,
                fontWeight = if (detail == null) FontWeight.Medium else FontWeight.Bold)
            if (detail != null) Text(stringResource(detail), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun IntroPreview(page: Int) = DesignPreview {
    OnboardingScreen(page, listOf(Sport.CYCLING), false, {}, {}, {}, false, null, {}, {}, {})
}

@ScreenPreview
@Preview(locale = "en", widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingPreview() = IntroPreview(0)
