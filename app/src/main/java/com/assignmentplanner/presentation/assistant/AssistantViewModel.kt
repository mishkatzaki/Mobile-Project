package com.assignmentplanner.presentation.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.assignmentplanner.data.repository.PlannerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

// An action the agent wants to run, waiting for the user's Confirm / Cancel.
data class PendingConfirmation(val id: String, val description: String)

data class Reply(
    val text: String,
    val result: String? = null,
    val openForm: Boolean = false,
    val pendingConfirmation: PendingConfirmation? = null,
    val openAssignmentId: Long? = null
)

data class Turn(val request: String, val reply: Reply? = null)

data class ChatState(
    val turns: List<Turn> = emptyList(),
    val draft: String = "",
    val loading: Boolean = false,
    val failed: Boolean = false
)

fun interface AssistantService {
    suspend fun respond(history: List<Turn>): Reply

    // Only agents that ask for confirmation override this.
    suspend fun confirm(id: String, approved: Boolean): Reply =
        Reply("There is nothing to confirm.")
}

class LocalAssistant(private val repository: PlannerRepository) : AssistantService {
    override suspend fun respond(history: List<Turn>): Reply {
        val request = history.last().request.lowercase()
        return when {
            listOf("deadline", "upcoming", "due").any { it in request } -> {
                val today = LocalDate.now()
                val upcoming = repository.getAssignments().first()
                    .filter { !it.isCompleted && !it.dueDate.isBefore(today) }
                    .sortedBy { it.dueDate }

                Reply(
                    "Upcoming deadlines",
                    upcoming.joinToString("\n") { "${it.dueDate}  ·  ${it.title}" }
                        .ifEmpty { "No upcoming deadlines." }
                )
            }

            "add" in request || "create" in request ->
                Reply(
                    "Open the assignment form to review the details and save.",
                    openForm = true
                )

            else -> Reply(
                "Local mode supports upcoming deadlines and opening the assignment form. " +
                        "Free-form AI requests need the connected agent."
            )
        }
    }
}

class AssistantViewModel(private val service: AssistantService) : ViewModel() {
    private val state = MutableStateFlow(ChatState())
    val uiState = state.asStateFlow()

    private val assignmentNavigationChannel = Channel<Long>(Channel.BUFFERED)
    val assignmentNavigation = assignmentNavigationChannel.receiveAsFlow()

    fun edit(value: String) = state.update { it.copy(draft = value) }

    fun send(request: String = state.value.draft) {
        if (request.isBlank() || state.value.loading) return

        val turns = state.value.turns + Turn(request.trim())
        state.update {
            it.copy(turns = turns, draft = "", loading = true, failed = false)
        }
        respond(turns)
    }

    fun retry() {
        if (!state.value.failed || state.value.loading) return

        state.update { it.copy(loading = true, failed = false) }
        respond(state.value.turns)
    }

    // The user pressed Confirm (approved = true) or Cancel (approved = false).
    fun confirm(approved: Boolean) {
        val index = state.value.turns.indexOfLast {
            it.reply?.pendingConfirmation != null
        }
        if (index < 0 || state.value.loading) return

        val pending = state.value.turns[index].reply!!.pendingConfirmation!!
        state.update { it.copy(loading = true, failed = false) }

        viewModelScope.launch {
            try {
                val reply = service.confirm(pending.id, approved)
                state.update { current ->
                    current.copy(
                        turns = current.turns.mapIndexed { i, turn ->
                            if (i == index) turn.copy(reply = reply) else turn
                        },
                        loading = false
                    )
                }
                reply.openAssignmentId?.let {
                    assignmentNavigationChannel.send(it)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                // The buttons stay on screen, so the user can try again.
                state.update { it.copy(loading = false) }
            }
        }
    }

    private fun respond(turns: List<Turn>) {
        viewModelScope.launch {
            try {
                val reply = service.respond(turns)
                state.update {
                    it.copy(
                        turns = turns.dropLast(1) + turns.last().copy(reply = reply),
                        loading = false
                    )
                }
                reply.openAssignmentId?.let {
                    assignmentNavigationChannel.send(it)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                state.update { it.copy(loading = false, failed = true) }
            }
        }
    }
}