package app.daze.night.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.File
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import javax.imageio.ImageIO

@Composable
internal fun DesktopReplayShareDialog(image: ImageBitmap, label: String, onDismiss: () -> Unit) {
    var message by remember(image) { mutableStateOf("") }
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 560, popup = true) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                DesktopStrings["share_my_replay", "Share my Replay"],
                style = MaterialTheme.typography.titleLarge,
            )
            Image(
                bitmap = image,
                contentDescription = DesktopStrings["your_replay", "Your Replay"],
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (message.isNotBlank()) {
                Text(message, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        message = runCatching {
                            if (DesktopReplayShareActions.save(image, label)) {
                                DesktopStrings["saved", "Saved"]
                            } else {
                                ""
                            }
                        }.getOrElse { DesktopStrings["d_replay_save_failed", "Couldn't save the image"] }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(DesktopStrings["save_image", "Save image"])
                }
                Button(
                    onClick = {
                        message = runCatching {
                            DesktopReplayShareActions.copyToClipboard(image)
                            DesktopStrings["copied", "Copied"]
                        }.getOrElse { DesktopStrings["d_replay_copy_failed", "Couldn't copy the image"] }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(DesktopStrings["copy_image", "Copy image"])
                }
            }
        }
    }
}

private object DesktopReplayShareActions {
    fun copyToClipboard(image: ImageBitmap) {
        val awt = image.toBufferedImage()
        Toolkit.getDefaultToolkit().systemClipboard.setContents(ImageTransferable(awt), null)
    }

    fun save(image: ImageBitmap, label: String): Boolean {
        val dialog = FileDialog(null as Frame?, "Save Replay image", FileDialog.SAVE)
        dialog.file = "daze-replay-${safeFilePart(label)}.png"
        return try {
            dialog.isVisible = true
            val selected = dialog.file?.let { File(dialog.directory, it) } ?: return false
            ImageIO.write(image.toBufferedImage(), "png", selected)
        } finally {
            dialog.dispose()
        }
    }

    private fun safeFilePart(value: String): String =
        value.trim().replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-').ifBlank { "replay" }

    private fun ImageBitmap.toBufferedImage(): BufferedImage {
        val pixels = IntArray(width * height)
        readPixels(pixels)
        return BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).apply {
            setRGB(0, 0, width, height, pixels, 0, width)
        }
    }
}

private class ImageTransferable(private val image: BufferedImage) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.imageFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = DataFlavor.imageFlavor == flavor

    override fun getTransferData(flavor: DataFlavor): Any {
        if (!isDataFlavorSupported(flavor)) throw java.awt.datatransfer.UnsupportedFlavorException(flavor)
        return image
    }
}
