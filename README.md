# Mobile-Project

## AI Assignment Assistant

This project includes an AI-powered assistant for managing assignments.

### Setup

To use the AI Assistant, you must add your own Gemini API key to the `local.properties` file in the project root:

```properties
GEMINI_API_KEY=your_actual_api_key_here
```

### Agent Architecture

The assistant uses an agentic loop with tool calling capability to manage assignments through the application's repository. It supports:
- `create_assignment`
- `get_assignments`
- `update_assignment`
- `mark_assignment_completed`
- `get_courses`

Sensitive actions (like updating assignments) require explicit user confirmation via the UI.
