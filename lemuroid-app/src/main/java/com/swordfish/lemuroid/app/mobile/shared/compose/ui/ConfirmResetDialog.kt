package com.swordfish.lemuroid.app.mobile.shared.compose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R

/**
 * Asks before something is reset or replaced: the title is the question, and the button names what
 * it does. It is red where something is lost.
 */
@Composable
fun ConfirmResetDialog(
    title: String,
    paragraphs: List<String>,
    action: String = stringResource(id = R.string.reset),
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    /** A second way to go ahead, shown between Cancel and [action]. */
    otherAction: String? = null,
    onOther: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.clipOnPadPadding(),
        title = { Text(text = title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                paragraphs.forEach { Text(text = it) }
            }
        },
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                colors =
                    if (isDestructive) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
            ) {
                Text(text = action)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.cancel))
            }
            if (otherAction != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOther()
                    },
                ) {
                    Text(text = otherAction)
                }
            }
        },
    )
}
