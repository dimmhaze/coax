package app.daze.night.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.MaterialTheme
import app.daze.night.sharedui.resources.Res
import app.daze.night.sharedui.resources.coax_black
import app.daze.night.sharedui.resources.coax_white
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** Theme-aware Coax mark with no background plate. */
@Composable
fun CoaxBrandMark(
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onDarkSurface: Boolean? = null,
) {
    val dark = onDarkSurface ?: (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val mark: DrawableResource = if (dark) Res.drawable.coax_white else Res.drawable.coax_black
    Image(
        painter = painterResource(mark),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Fit,
    )
}
