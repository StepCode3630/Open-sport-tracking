package org.ssmap.design.screens.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ssmap.R
import org.ssmap.design.preview.ScreenPreview
import org.ssmap.design.theme.Spacing

@Composable
internal fun WelcomePage(height: Dp) {
    val preview = androidx.compose.ui.platform.LocalInspectionMode.current
    val trace = remember { Animatable(if (preview) 1f else 0f) }
    LaunchedEffect(Unit) { trace.animateTo(1f, tween(1200)) }
    MapHeader(height * .87f, R.drawable.map_sport_dark) {
        val gold = MaterialTheme.colorScheme.primaryContainer
        Canvas(Modifier.matchParentSize().padding(top = if (height < 310.dp) 56.dp else 0.dp)) {
            val route = Path().apply {
                moveTo(size.width * .18f, size.height * .62f)
                for ((x, y) in listOf(.28f to .50f, .30f to .42f, .29f to .36f, .37f to .38f,
                    .45f to .35f, .48f to .30f, .54f to .33f, .57f to .28f, .61f to .31f,
                    .63f to .26f, .71f to .29f)) lineTo(x * size.width, y * size.height)
            }
            val measure = PathMeasure().apply { setPath(route, false) }
            val path = Path()
            measure.getSegment(0f, measure.length * trace.value, path, true)
            drawPath(path, gold, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val start = Offset(size.width * .18f, size.height * .62f)
            drawCircle(gold, 6.dp.toPx(), start)
            drawCircle(Color.White, 3.dp.toPx(), start)
        }
        val shape = RoundedCornerShape(24.dp)
        Image(painterResource(R.drawable.onboarding_logo), null, Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 12.dp).size((height * .32f).coerceAtMost(146.dp))
            .graphicsLayer {
                alpha = (trace.value * 4).coerceAtMost(1f)
                scaleX = .94f + alpha * .06f
                scaleY = scaleX
            }.clip(shape).border(1.dp, MaterialTheme.colorScheme.outline, shape))
    }
    Text(stringResource(R.string.intro_brand), Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
    Text(stringResource(R.string.library_attribution), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.padding(Spacing.page), verticalArrangement = Arrangement.spacedBy(Spacing.page)) {
        IntroHeading(R.string.intro_welcome)
        IntroLine(R.drawable.ic_intro_code, R.string.intro_open)
        IntroLine(R.drawable.ic_intro_shield, R.string.intro_local)
        IntroLine(R.drawable.ic_tab_profile, R.string.intro_account)
    }
}

@ScreenPreview
@Preview(locale = "en", widthDp = 390, heightDp = 844)
@Composable
private fun WelcomePreview() = IntroPreview(0)
