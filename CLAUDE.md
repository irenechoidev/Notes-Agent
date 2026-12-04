# CLAUDE.md

## Project

Java 21 console notes assistant backed by the Google Gemini API (function calling / tool use). Maven build. Single module under `agent-core/`.

## Build & run

```bash
# from agent-core/
mvn -q compile exec:java          # run the agent
mvn test                          # run tests
mvn -q package -DskipTests        # build fat jar (if configured)
```

Requires `GEMINI_API_KEY` env var. Notes are read/written to `notes.json` in the working directory (the repo root when launched via `mvn exec:java`).

## Key files

| File | Role |
|---|---|
| `agent-core/src/main/java/com/example/notes/NotesAgent.java` | Entry point, agent loop, Gemini client setup |
| `agent-core/src/main/java/com/example/notes/NoteTools.java` | Tool definitions sent to model + Java execution logic |
| `agent-core/src/main/java/com/example/notes/NoteStore.java` | JSON persistence (atomic write via temp file + rename) |
| `agent-core/src/main/java/com/example/notes/Note.java` | Data record: id, text, tags, createdAt |
| `agent-core/pom.xml` | Dependencies: `google-genai 1.5.0`, `junit-jupiter 5.11.4` |
| `notes.json` | Runtime data file (not source, committed for convenience) |

## Architecture notes

- **Agent loop** (`NotesAgent.runAgentLoop`): calls Gemini, checks for function calls, dispatches to `NoteTools.execute`, feeds results back, repeats up to `MAX_TOOL_ROUNDS = 10`.
- **Tool definitions** are static `FunctionDeclaration` constants in `NoteTools.ALL` — edit there to add/remove tools.
- **Delete guardrail**: `delete_note` calls `askUser.test(...)` before touching storage. In production this is a console prompt; in tests it's a lambda — the model cannot bypass it.
- **History management**: `NotesAgent.chat` rolls back `history` on exception so a failed API call doesn't corrupt the conversation state.
- **NoteStore** writes to a `.tmp` sibling then atomically renames — a mid-write crash cannot corrupt `notes.json`.

## Model

`gemini-3.5-flash-lite` (see `NotesAgent.MODEL`). To switch models, change that constant.

## Adding a tool

1. Add a `FunctionDeclaration` entry to `NoteTools.ALL`.
2. Add a `case "tool_name" -> ...` branch in `NoteTools.execute`.
3. Implement the private handler method.
No other files need changing.