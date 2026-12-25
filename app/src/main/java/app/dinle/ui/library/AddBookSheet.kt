package app.dinle.ui.library

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.dinle.R
import app.dinle.ui.common.DinleSheet
import app.dinle.ui.common.SectionTitle
import app.dinle.ui.common.forBookText

/** Issue #75: files, or the one linked folder. [folder] is its name; null while none is linked. */
@Composable
fun AddBookSheet(
    folder: String?,
    onFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onSync: () -> Unit,
    onUnlink: () -> Unit,
    onDismiss: () -> Unit,
) {
    DinleSheet(title = stringResource(R.string.import_title), onDismiss = onDismiss) {
        Choice(R.drawable.ic_file, stringResource(R.string.import_files), stringResource(R.string.import_files_help), onFiles)
        if (folder == null) {
            Choice(R.drawable.ic_folder, stringResource(R.string.import_folder_link), stringResource(R.string.import_folder_link_help), onPickFolder)
        } else {
            SectionTitle(stringResource(R.string.import_folder_linked))
            Text(folder, style = MaterialTheme.typography.titleMedium.forBookText(), modifier = Modifier.fillMaxWidth())
            Choice(R.drawable.ic_sync, stringResource(R.string.import_folder_sync), stringResource(R.string.import_folder_sync_help), onSync)
            Choice(R.drawable.ic_folder, stringResource(R.string.import_folder_change), null, onPickFolder)
            Choice(R.drawable.ic_close, stringResource(R.string.import_folder_unlink), stringResource(R.string.import_folder_unlink_help), onUnlink)
        }
    }
}

@Composable
private fun Choice(@DrawableRes icon: Int, title: String, help: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 16.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (help != null) {
                Text(help, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
