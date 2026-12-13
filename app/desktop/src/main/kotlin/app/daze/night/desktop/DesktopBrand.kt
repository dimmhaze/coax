package app.daze.night.desktop

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daze.night.sharedui.resources.Res as SharedRes
import app.daze.night.sharedui.resources.ic_logo
import kotlinx.coroutines.delay
import kotlin.math.sqrt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** The Daze mark, the same vector the phone and TV draw. */
@Composable
internal fun DazeLogo(
    modifier: Modifier = Modifier,
    contentDescription: String? = "Daze",
    tint: Color = LocalContentColor.current,
) {
    Icon(painterResource(SharedRes.drawable.ic_logo), contentDescription, modifier, tint = tint)
}

/** A short black startup mark while the first frame of the library loads. */
@Composable
internal fun DazeStartupPulse(onFinished: () -> Unit) {
    val pulse by rememberInfiniteTransition().animateFloat(
        initialValue = 0.88f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(220), RepeatMode.Reverse),
    )
    LaunchedEffect(Unit) { delay(900); onFinished() }
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        DazeLogo(
            Modifier.size(32.dp).graphicsLayer { scaleX = pulse; scaleY = pulse },
            tint = Color.White,
        )
    }
}

/** The About page: the phone's footer, plus the credit the desktop code carries from Vyon. */
@Composable
internal fun DazeAbout(versionName: String, versionCode: Int, onLicenses: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DazeLogo(Modifier.size(28.dp), tint = Color.White)
        Text("daze", style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Text(
            "Version $versionName ($versionCode)\nmaintained by rever",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { DesktopExternalLinks.open("https://github.com/stillrever/daze") }) { Text("GitHub") }
            TextButton(onClick = { DesktopExternalLinks.open("https://daze.icu/") }) { Text("Website") }
            TextButton(onClick = onLicenses) { Text("Licenses") }
        }
        Text(
            "The desktop app is based on Vyon by bxane. " +
                "Free software under the GNU GPL v3.0.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The Daze mark as PNG bytes, for the places that take a bitmap rather than a composable: the
 * tray, the window icon and the artwork placeholder. Drawn from the same diamond as `ic_logo`
 * (viewport 340 x 464) on the dark tile the packaged icons use.
 */
internal fun dazeMarkPng(size: Int = 256): ByteArray {
    val surface = Surface.makeRasterN32Premul(size, size)
    val canvas = surface.canvas
    val s = size.toFloat()
    canvas.drawRRect(RRect.makeXYWH(0f, 0f, s, s, s * 0.22f), Paint().apply { color = 0xFF161719.toInt(); isAntiAlias = true })
    val h = s * 0.56f
    val w = h * 340f / 464f
    // A square turned 45 degrees, then narrowed: Skia's Path API differs between skiko builds,
    // the canvas transforms do not.
    val side = h / sqrt(2f)
    canvas.save()
    canvas.translate(s / 2f, s / 2f)
    canvas.scale(w / h, 1f)
    canvas.rotate(45f)
    canvas.drawRect(Rect.makeXYWH(-side / 2f, -side / 2f, side, side), Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true })
    canvas.restore()
    return surface.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
}
