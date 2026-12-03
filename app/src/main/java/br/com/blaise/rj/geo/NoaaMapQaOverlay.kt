package br.com.blaise.rj.geo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.delay

internal val LocalNoaaQaLayers =
    staticCompositionLocalOf<NoaaQaLayers?> { null }

internal data class NoaaQaFrame(
    val layers: NoaaQaLayers?,
    val nowMillis: Long
)

@Composable
internal fun rememberNoaaQaFrame(): NoaaQaFrame {

    val httpLayers = rememberNoaaHttpLayers()
    val layers = LocalNoaaQaLayers.current ?: httpLayers

    val now by produceState(
        initialValue = System.currentTimeMillis(),
        key1 = layers
    ) {
        while (layers != null) {
            value = System.currentTimeMillis()
            delay(1000L)
        }
    }

    return NoaaQaFrame(layers, now)
}

internal fun DrawScope.drawNoaaQaOverlay(
    frame: NoaaQaFrame,
    project: (Double, Double) -> Offset
) {
    val layers = frame.layers ?: return

    val now = System.currentTimeMillis()

    fun visible(p: Offset): Boolean =
        p.x.isFinite() && p.y.isFinite() &&
        p.x in 0f..size.width &&
        p.y in 0f..size.height

    layers.infrared?.currentPoints(now)
        ?.forEach { point ->

            val p = project(
                point.longitude, point.latitude
            )

            if (visible(p)) {
                drawCircle(
                    color = Color(0xFFB39DDB),
                    radius = 2.5f,
                    center = p,
                    style = Stroke(width = 1.2f)
                )
            }
        }

    layers.lightning?.currentPoints(now)
        ?.forEach { point ->

            val p = project(
                point.longitude, point.latitude
            )

            if (visible(p)) {
                drawCircle(
                    color = Color(0xFFFFD54F),
                    radius = 3.5f,
                    center = p
                )
            }
        }
}
