package com.jemcik.jemrec.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.jemcik.jemrec.Prefs
import com.jemcik.jemrec.R
import com.jemcik.jemrec.recordings.BookmarkBackup
import com.jemcik.jemrec.text.words

@Composable
internal fun BookmarkBackupRow(vm: MainViewModel) {
    val app = LocalContext.current
    var linked by remember { mutableStateOf(BookmarkBackup.linked(app)) }
    DisposableEffect(app) {
        val stop = Prefs.watch(app, BookmarkBackup.URI) { linked = BookmarkBackup.linked(app) }
        onDispose { stop() }
    }
    var show by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        if (it != null) vm.linkBookmarks(it, restore = false)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.linkBookmarks(it, restore = true)
    }
    SettingsRow(
        title = words(R.string.bookmark_backup),
        summary = words(if (linked) R.string.bookmark_linked else R.string.bookmark_summary),
        icon = SettingsIcons.Folder,
        onClick = { show = true },
    )
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text(words(R.string.bookmark_backup)) },
        text = { Text(words(R.string.bookmark_help)) },
        confirmButton = {
            TextButton(onClick = { show = false; create.launch("JemRec-bookmarks.txt") }) { Text(words(R.string.bookmark_create)) }
        },
        dismissButton = {
            TextButton(onClick = { show = false; open.launch(arrayOf("*/*")) }) { Text(words(R.string.bookmark_restore)) }
        },
    )
}
