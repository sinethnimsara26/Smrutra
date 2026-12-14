package com.smrutra.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun DeckImportDialog(app: AppController, preview: ImportPreview, decks: List<Deck>) {
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf(preview.suggestedDeck) }
    var menuOpen by remember { mutableStateOf(false) }
    val creating = selection == "new"
    val destination = when (selection) {
        null -> ImportDeck.LanguageDefaults
        "new" -> ImportDeck.Named(name)
        else -> ImportDeck.Existing(checkNotNull(selection))
    }
    AlertDialog(
        onDismissRequest = { if (!app.busy) app.pendingImport = null },
        title = { Text("Import preview") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${preview.added} new · ${preview.updated} updated · ${preview.unchanged} unchanged")
                Text("Updated items keep their deck and review history.")
                if (preview.added > 0) {
                    Text("Deck for new items")
                    Box {
                        OutlinedButton(onClick = { menuOpen = true }) {
                            Text(if (creating) "Create named deck" else decks.find { it.id == selection }?.name ?: "By language")
                        }
                        DropdownMenu(menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text("By language") }, onClick = { selection = null; menuOpen = false })
                            DropdownMenuItem(text = { Text("Create named deck") }, onClick = { selection = "new"; menuOpen = false })
                            decks.forEach { deck ->
                                DropdownMenuItem(text = { Text(deck.name) }, onClick = { selection = deck.id; menuOpen = false })
                            }
                        }
                    }
                    if (creating) {
                        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(),
                            label = { Text("Deck name") }, singleLine = true)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { app.apply(preview, destination) },
                enabled = !app.busy && (!creating || name.isNotBlank())) { Text("Apply import") }
        },
        dismissButton = {
            TextButton(onClick = { app.pendingImport = null }, enabled = !app.busy) { Text("Cancel") }
        },
    )
}
