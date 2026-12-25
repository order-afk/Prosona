package app.dinle.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.dinle.R
import app.dinle.importer.BatchProgress
import app.dinle.importer.BatchSummary
import app.dinle.importer.FailedFile
import app.dinle.importer.ImportResult
import app.dinle.ui.common.DinleSheet
import app.dinle.ui.common.forBookText
import app.dinle.ui.common.messageRes
import app.dinle.ui.common.readInLayoutDirection
import app.dinle.ui.common.screenMargin

/** Issue #75: how far a batch is, above the books, which stay usable. Not a live region: it changes with every file. */
@Composable
fun ImportProgressBar(progress: BatchProgress, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val total = progress.total
    Column(modifier.fillMaxWidth().padding(horizontal = screenMargin(), vertical = 4.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    progress.stopping -> stringResource(R.string.import_stopping)
                    total == null -> stringResource(R.string.import_scanning)
                    else -> stringResource(R.string.import_progress, progress.done, total)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            // Gone rather than disabled: at 200% "stopping" needs the whole line in some languages.
            if (!progress.stopping) TextButton(onClick = onStop) { Text(stringResource(R.string.import_stop)) }
        }
        if (total == null || total == 0) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = { progress.done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** What a batch did, with every file that could not be added and why. */
@Composable
fun ImportSummarySheet(summary: BatchSummary, onDismiss: () -> Unit) {
    val title = stringResource(if (summary.stopped) R.string.import_stopped_title else R.string.import_done_title)
    // Lazy: a folder of scans can fail hundreds of times.
    DinleSheet(title = title, onDismiss = onDismiss, scrollable = false) {
        LazyColumn(Modifier.padding(top = 8.dp)) {
            item {
                if (summary.files == 0 && !summary.stopped) {
                    Note(stringResource(R.string.import_none_found))
                } else {
                    CountLine(stringResource(R.string.import_count_added), summary.added)
                    CountLine(stringResource(R.string.import_count_present), summary.alreadyPresent)
                    if (summary.removedEarlier > 0) {
                        CountLine(stringResource(R.string.import_count_removed), summary.removedEarlier)
                        Note(stringResource(R.string.import_removed_help, stringResource(R.string.import_files)))
                    }
                    if (summary.failed.isNotEmpty()) CountLine(stringResource(R.string.import_count_failed), summary.failed.size)
                }
                if (summary.incomplete) Note(stringResource(R.string.import_incomplete))
            }
            items(summary.failed) { FailedRow(it) }
        }
    }
}

@Composable
private fun FailedRow(file: FailedFile) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        file.name?.let { Text(it, style = MaterialTheme.typography.bodyMedium.forBookText(), modifier = Modifier.fillMaxWidth()) }
        Text(
            when (val result = file.result) {
                is ImportResult.Rejected -> stringResource(result.reason.messageRes())
                is ImportResult.Failed -> stringResource(R.string.library_import_failed, result.reason)
                else -> ""
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

/** The linked folder was moved, renamed or deleted, or its access was taken back. Nothing in the library changed. */
@Composable
fun FolderUnavailableDialog(onPickFolder: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.readInLayoutDirection(),
        title = { Text(stringResource(R.string.import_folder_lost_title)) },
        // Scrolls: at 200% it is taller than a small phone allows a dialog to be.
        text = { Text(stringResource(R.string.import_folder_lost_body), Modifier.verticalScroll(rememberScrollState())) },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        confirmButton = { TextButton(onClick = onPickFolder) { Text(stringResource(R.string.import_folder_link)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
