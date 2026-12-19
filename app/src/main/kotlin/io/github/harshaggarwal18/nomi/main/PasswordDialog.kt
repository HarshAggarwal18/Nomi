package io.github.harshaggarwal18.nomi.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.core.BackupCrypto
import io.github.harshaggarwal18.nomi.ui.Nomi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A question about the backup password that the home screen is waiting on. */
sealed interface PasswordAsk {
    /** Set (or change) the password that locks backups, then [then]. */
    class Set(val changing: Boolean, val then: () -> Unit) : PasswordAsk

    /** A backup is locked: try a password on [sealed], then [then] if it opens. */
    class Unlock(val sealed: String, val then: () -> Unit) : PasswordAsk
}

/**
 * Setting the backup password, or opening a locked backup. Checking a password takes a moment
 * on purpose (that is what makes guessing slow), so it runs off the main thread.
 */
@Composable
fun PasswordDialog(
    ask: PasswordAsk,
    onSet: (String) -> Unit,
    onTry: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var first by remember(ask) { mutableStateOf("") }
    var again by remember(ask) { mutableStateOf("") }
    var problem by remember(ask) { mutableStateOf<String?>(null) }
    var busy by remember(ask) { mutableStateOf(false) }

    val setting = ask is PasswordAsk.Set
    fun submit() {
        if (busy) return
        if (setting) {
            problem = when {
                first.length < BackupCrypto.MIN_PASSWORD -> "Use at least ${BackupCrypto.MIN_PASSWORD} characters"
                first != again -> "The two don't match"
                else -> null
            }
            if (problem == null) {
                busy = true
                scope.launch {
                    withContext(Dispatchers.Default) { onSet(first) }
                    busy = false
                }
            }
        } else {
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.Default) { onTry(first) }
                busy = false
                if (!ok) problem = "That password doesn't open this backup"
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                when {
                    ask is PasswordAsk.Unlock -> "This backup is locked"
                    (ask as PasswordAsk.Set).changing -> "Change backup password"
                    else -> "Lock your backups"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (setting) {
                        "Your backups (Google account, file or folder) are locked with this password. " +
                            "You'll need it to restore on a new phone. If you forget it, the backup can't be opened, not even by Nomi."
                    } else {
                        "Type the password you set when this backup was made."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it; problem = null },
                    label = { Text("Backup password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.semantics { contentDescription = "Backup password" },
                )
                if (setting) {
                    OutlinedTextField(
                        value = again,
                        onValueChange = { again = it; problem = null },
                        label = { Text("Again") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.semantics { contentDescription = "Backup password again" },
                    )
                }
                problem?.let { Text(it, color = Nomi.Overdue, style = MaterialTheme.typography.bodySmall) }
                if (busy) Text("Checking\u2026", style = MaterialTheme.typography.bodySmall, color = Nomi.Muted)
            }
        },
        confirmButton = {
            TextButton(onClick = ::submit, enabled = !busy) { Text(if (setting) "Lock my backups" else "Open") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Not now") }
        },
    )
}
