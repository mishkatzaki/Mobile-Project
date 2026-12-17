package com.assignmentplanner

import android.app.Application
import com.assignmentplanner.agent.AgentAssistant
import com.assignmentplanner.agent.AgentLoop
import com.assignmentplanner.agent.llm.GeminiClient
import com.assignmentplanner.agent.tools.ToolExecutor
import com.assignmentplanner.agent.tools.ToolValidator
import com.assignmentplanner.data.local.AppDatabase
import com.assignmentplanner.data.repository.PlannerRepository
import com.assignmentplanner.data.repository.RoomPlannerRepository
import com.assignmentplanner.presentation.assistant.AssistantService
import com.assignmentplanner.presentation.assistant.LocalAssistant

class PlannerApplication : Application() {
    val repository: PlannerRepository by lazy {
        val db = AppDatabase.get(this)
        RoomPlannerRepository(db.courseDao(), db.assignmentDao())
    }

    private val llm by lazy { GeminiClient(BuildConfig.GEMINI_API_KEY) }

    /** The Gemini agent, or Member 1's local assistant when no API key is configured. */
    fun createAssistant(): AssistantService =
        if (BuildConfig.GEMINI_API_KEY.isBlank()) {
            LocalAssistant(repository)
        } else {
            AgentAssistant(AgentLoop(llm, ToolValidator(repository), ToolExecutor(repository)))
        }
}