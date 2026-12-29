package org.ssmap.design.screens.profile

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.colorResource
import org.ssmap.R
import kotlin.math.sin
import kotlinx.coroutines.flow.first

@Composable
internal fun Modifier.aurora(focused: Boolean, thinking: Boolean, replies: Int): Modifier {
    val base = MaterialTheme.colorScheme.background
    val dark = base.luminance() < 0.5f
    val blue = colorResource(if (dark) R.color.wisteria_blue else R.color.aurora_blue_day)
    val violet = colorResource(if (dark) R.color.aurora_violet else R.color.aurora_violet_day)
    val cyan = colorResource(if (dark) R.color.aurora_cyan else R.color.aurora_cyan_day)
    val preview = LocalInspectionMode.current
    val paint = remember(base, blue, violet, cyan, preview) {
        if (Build.VERSION.SDK_INT >= 33 && !preview) auroraBrush(base, blue, violet, cyan) else null
    }
    val energy by animateFloatAsState(if (thinking) 1f else 0f, tween(650), label = "Thinking")
    val glow by animateFloatAsState(if (focused) 1f else 0f, tween(400), label = "Composer")
    val calm by animateFloatAsState(if (replies > 0) 0.26f else 0f, tween(900), label = "Reading")
    val reveal = remember { Animatable(if (preview) 1f else 0f) }
    val wave = remember { Animatable(1f) }
    var pending by remember { mutableIntStateOf(-1) }
    LaunchedEffect(thinking, replies) {
        val received = pending >= 0 && replies > pending
        pending = if (thinking) replies else -1
        if (received) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(1700))
        }
    }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(800)) }
    if (!preview) LaunchedEffect(Unit) {
        val scale = coroutineContext[MotionDurationScale]
        var last = withFrameNanos { it }
        while (true) {
            val duration = scale?.scaleFactor ?: 1f
            if (duration == 0f) {
                snapshotFlow { scale?.scaleFactor }.first { it != 0f }
                last = withFrameNanos { it }
            } else {
                val now = withFrameNanos { it }
                if (now - last >= 32_000_000L) {
                    phase += (now - last).coerceAtMost(100_000_000L) * 1e-9f * (0.32f + energy * 0.85f) / duration
                    last = now
                }
            }
        }
    }
    return drawBehind {
        val intensity = reveal.value * (0.88f - calm + 0.12f * energy)
        if (paint != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            paint(phase, intensity, glow, wave.value)
        } else {
            drawRect(base)
            val x = size.width * (0.5f + 0.37f * sin(phase))
            val radius = size.maxDimension * 0.72f
            fun halo(color: Color, center: Offset, strength: Float) {
                drawRect(Brush.radialGradient(listOf(color, Color.Transparent), center, radius),
                    alpha = intensity * strength)
            }
            halo(blue, Offset(x, size.height * 0.25f), 0.65f)
            halo(violet, Offset(size.width - x, size.height * 0.62f), 0.72f)
            halo(cyan, Offset(x, size.height * 0.92f), 0.36f + glow * 0.22f)
            if (wave.value < 1f) halo(cyan, Offset(center.x, size.height * (1f - wave.value)), 0.35f * (1f - wave.value))
        }
    }
}

@RequiresApi(33)
private fun auroraBrush(base: Color, blue: Color, violet: Color, cyan: Color):
    DrawScope.(Float, Float, Float, Float) -> Unit {
    val shader = RuntimeShader(AURORA)
    shader.setColorUniform("base", base.toArgb())
    shader.setColorUniform("blue", blue.toArgb())
    shader.setColorUniform("violet", violet.toArgb())
    shader.setColorUniform("cyan", cyan.toArgb())
    val brush = ShaderBrush(shader)
    return { phase, intensity, glow, wave ->
        shader.setFloatUniform("resolution", size.width, size.height)
        shader.setFloatUniform("motion", phase, intensity, glow, wave)
        drawRect(brush)
    }
}

private const val AURORA = """
uniform float2 resolution;
uniform float4 motion;
layout(color) uniform half4 base;
layout(color) uniform half4 blue;
layout(color) uniform half4 violet;
layout(color) uniform half4 cyan;

half4 main(float2 pixel) {
    float2 uv = pixel / resolution;
    float t = motion.x;
    float x = uv.x + 0.24 * sin(4.1 * uv.y + t * 0.73);
    float y = uv.y + 0.32 * (x - 0.5) + 0.13 * sin(5.0 * x - t)
            + 0.055 * sin(8.0 * x + 3.0 * uv.y + t * 0.57);
    float fold = y + 0.08 * sin(8.0 * y + x * 3.0 - t * 0.85);
    float ribbon = 0.5 + 0.5 * cos(10.0 * fold + 0.8 * sin(t));
    float hue = 0.5 + 0.5 * sin(x * 4.0 - y * 3.5 + 0.63 * t);
    half3 sky = mix(blue.rgb, violet.rgb, hue);
    sky = mix(sky, cyan.rgb, smoothstep(0.5, 1.0, ribbon) * (1.0 - hue * 0.85));
    float light = 0.22 + 0.68 * ribbon;
    float pulse = 1.0 - smoothstep(0.0, 0.18, abs(uv.y - 1.2 + 1.4 * motion.w));
    float composer = motion.z * (1.0 - smoothstep(0.0, 0.14, abs(uv.y - 0.73)));
    light += 0.25 * composer;
    sky = mix(sky, cyan.rgb, pulse * 0.55);
    light += pulse * 0.35;
    float edge = smoothstep(0.03, 0.26, uv.y) * smoothstep(0.0, 0.19, 1.0 - uv.y);
    float readable = 0.62 + 0.38 * smoothstep(0.035, 0.18, abs(uv.y - 0.53));
    float strength = min(light, 1.0) * motion.y * (0.34 + 0.66 * edge) * readable;
    strength *= 1.0 - motion.z * 0.55 * smoothstep(0.70, 0.83, uv.y);
    sky = mix(sky, cyan.rgb, composer * 0.55);
    half3 color = mix(base.rgb, sky, strength);
    float grain = fract(52.982 * fract(dot(pixel, float2(0.06711, 0.00584)))) - 0.5;
    return half4(color + grain * 0.036, 1.0);
}
"""
