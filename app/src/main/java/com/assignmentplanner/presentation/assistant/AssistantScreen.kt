package com.assignmentplanner.presentation.assistant

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assignmentplanner.PlannerApplication
import kotlinx.coroutines.flow.collect
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(back: () -> Unit, add: () -> Unit, onOpenAssignment: (Long) -> Unit) {
    val app = LocalContext.current.applicationContext as PlannerApplication
    // NEW: the application picks the Gemini agent, or the local assistant if there is no API key.
    val model = viewModel<AssistantViewModel> { AssistantViewModel(app.createAssistant()) }
    LaunchedEffect(model) {
        model.assignmentNavigation.collect { assignmentId ->
            onOpenAssignment(assignmentId)
        }
    }
    val state by model.uiState.collectAsStateWithLifecycle()
    val scroll = rememberLazyListState()
    LaunchedEffect(state.turns, state.loading) {
        if (state.turns.isNotEmpty()) scroll.animateScrollToItem(state.turns.lastIndex)
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Planner assistant") }, navigationIcon = {
            TextButton(onClick = back) { Text("Back") }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scroll,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.turns.isEmpty()) item { Text("What would you like to plan?", style = MaterialTheme.typography.titleLarge) }
                items(state.turns) { turn ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(Modifier.align(Alignment.End), shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(turn.request, Modifier.padding(12.dp))
                        }
                        turn.reply?.let { reply ->
                            Text(reply.text)
                            reply.result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            // NEW: Confirm / Cancel for actions that need the user's approval.
                            reply.pendingConfirmation?.let { pending ->
                                Text(pending.description, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { model.confirm(true) }, enabled = !state.loading) { Text("Confirm") }
                                    OutlinedButton(onClick = { model.confirm(false) }, enabled = !state.loading) { Text("Cancel") }
                                }
                            }
                            if (reply.openForm) OutlinedButton(onClick = add) { Text("Open assignment form") }
                        }
                    }
                }
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.failed) {
                Text("Couldn’t get a response.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = model::retry) { Text("Retry") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Upcoming deadlines", "Add assignment").forEach { suggestion ->
                    AssistChip(onClick = { model.send(suggestion) }, enabled = !state.loading, label = { Text(suggestion) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(state.draft, model::edit, Modifier.weight(1f), maxLines = 3,
                    label = { Text("Message") })
                TextButton(onClick = { model.send() }, enabled = state.draft.isNotBlank() && !state.loading) { Text("Send") }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}