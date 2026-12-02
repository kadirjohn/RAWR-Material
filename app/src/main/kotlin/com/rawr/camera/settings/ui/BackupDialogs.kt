package com.rawr.camera.settings.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rawr.camera.i18n.tr
import com.rawr.camera.settings.preferences.BackupSection

internal sealed interface BackupDialog {
    data class Sections(
        val title: String,
        val confirm: String,
        val offered: List<BackupSection>,
        val onCancel: () -> Unit,
        val onChosen: (Set<BackupSection>) -> Unit
    ) : BackupDialog

    data class RestoreList(
        val files: List<Triple<String, Long, Uri>>,
        val onChosen: (String, Uri) -> Unit
    ) : BackupDialog
}

@Composable
internal fun BackupDialogContent(dialog: BackupDialog, onClose: () -> Unit) {
    when (dialog) {
        is BackupDialog.Sections -> {
            var checked by remember(dialog) { mutableStateOf(dialog.offered.filter { it.defaultOn }.toSet()) }
            val cancel = { onClose(); dialog.onCancel() }
            AlertDialog(
                onDismissRequest = cancel,
                title = { Text(dialog.title) },
                text = {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(dialog.offered) { _, section ->
                            val selected = section in checked
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag(SettingsTestTags.row("Backup", section.name))
                                    .toggleable(selected, role = Role.Checkbox) {
                                        checked = if (it) checked + section else checked - section
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
                                Text(tr(section.label))
                            }
                        }
                    }
                },
                dismissButton = { BackupCancelButton(cancel) },
                confirmButton = {
                    TextButton(
                        onClick = { onClose(); dialog.onChosen(checked) },
                        enabled = checked.isNotEmpty(),
                        modifier = Modifier.testTag(SettingsTestTags.row("Backup", "confirm_dialog"))
                    ) { Text(tr(dialog.confirm)) }
                }
            )
        }
        is BackupDialog.RestoreList -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(tr("Restore backup")) },
            text = {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(dialog.files) { index, (name, _, uri) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag(SettingsTestTags.row("Backup", "file_$index"))
                                .clickable {
                                    onClose()
                                    dialog.onChosen(name, uri)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) { Text(name) }
                    }
                }
            },
            confirmButton = { BackupCancelButton(onClose) }
        )
    }
}

@Composable
private fun BackupCancelButton(onClick: () -> Unit) {
    TextButton(
        onClick, modifier = Modifier.testTag(SettingsTestTags.row("Backup", "cancel_dialog"))
    ) { Text(tr("Cancel")) }
}
