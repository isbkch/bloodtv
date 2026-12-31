package com.bloodtv.tv

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** [allowNote] is about allowing installs from BloodTV. [notes] is null where nothing can open the page. */
@Composable
internal fun UpdateDialog(
    stage: UpdateStage,
    installed: String,
    checksAtLaunch: Boolean,
    @StringRes allowNote: Int?,
    notes: Intent?,
    onNotes: (Intent) -> Unit,
    onInstall: () -> Unit,
    onCheck: () -> Unit,
    onChecksAtLaunch: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, detail) = when (stage) {
        UpdateStage.Idle, UpdateStage.Checking ->
            words(R.string.checking_for_updates) to words(R.string.you_have_version, installed)
        UpdateStage.UpToDate -> words(R.string.up_to_date) to words(R.string.is_latest, installed)
        is UpdateStage.Available ->
            words(R.string.update_available, stage.release.version) to words(R.string.update_keeps_data, installed)
        is UpdateStage.Downloading ->
            words(R.string.downloading_update, stage.release.version) to words(R.string.downloading_help)
        is UpdateStage.Failed -> words(R.string.update_failed) to words(stage.why)
    }
    val main = remember { FocusRequester() }
    val input = LocalInputModeManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgPanel,
        titleContentColor = TextPrimary,
        textContentColor = TextPrimary,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.width(420.dp)) {
                Text(detail, fontSize = 14.sp)
                if (stage is UpdateStage.Available && allowNote != null) {
                    Text(words(allowNote), color = TextMuted, fontSize = 12.sp)
                }
                TvActionButton(
                    label = words(if (checksAtLaunch) R.string.auto_check_on else R.string.auto_check_off),
                    accent = false,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onChecksAtLaunch(!checksAtLaunch) },
                )
            }
        },
        confirmButton = {
            DialogButtons {
                val focused = Modifier.focusRequester(main)
                when (stage) {
                    is UpdateStage.Available -> {
                        if (notes != null) TvActionButton(words(R.string.whats_new), false) { onNotes(notes) }
                        TvActionButton(words(R.string.not_now), false, onClick = onDismiss)
                        TvActionButton(words(R.string.install_update), true, focused, onInstall)
                    }
                    is UpdateStage.Failed -> {
                        TvActionButton(words(R.string.close), false, onClick = onDismiss)
                        TvActionButton(words(R.string.check_again), true, focused, onCheck)
                    }
                    else -> TvActionButton(words(R.string.close), false, focused, onDismiss)
                }
                // The buttons change with the stage, which would leave a remote with nothing in focus. Asked for in here,
                // since the dialog's content comes after the screen behind it: any earlier there is no button yet.
                LaunchedEffect(stage) {
                    if (input.inputMode != InputMode.Touch) main.requestFocus()
                }
            }
        },
    )
}
