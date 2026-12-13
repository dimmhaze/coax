package app.daze.night.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun DesktopDataTransferImportDialog() {
    val error by DesktopDataTransfer.importError.collectAsState()
    error?.let {
        val wrongApp = it == "That backup is from another app"
        DesktopDialogPanel(
            onDismiss = DesktopDataTransfer::dismissImportError,
            maxWidth = 440,
            popup = true,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp)) {
                Text(
                    if (wrongApp) {
                        DesktopStrings["d_import_wrong_app_title", "This file isn't a Daze backup"]
                    } else {
                        DesktopStrings["d_import_failed_title", "Couldn't import backup"]
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (wrongApp) {
                        DesktopStrings[
                            "d_import_wrong_app_body",
                            "Choose a Daze, Aveu, BitChord or Nuvx JSON export, a Convx .backup, or a Metrolist .zip file.",
                        ]
                    } else {
                        it
                    },
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 7.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                TextButton(onClick = DesktopDataTransfer::dismissImportError) {
                    Text(DesktopStrings["done", "Done"], color = Color.White)
                }
            }
        }
    }
}
