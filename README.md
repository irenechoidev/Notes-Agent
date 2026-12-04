# Notes Agent

A conversational console assistant that lets you save, search, and delete personal notes using natural language. Powered by the Google Gemini API with function calling.

## Prerequisites

- Java 21+
- Maven 3.8+
- A [Google AI Studio](https://aistudio.google.com/) API key

## Setup

```bash
export GEMINI_API_KEY=your_key_here
```

## Run

```bash
cd agent-core
mvn -q compile exec:java
```

Notes are persisted in `notes.json` relative to the working directory.

## Example session

```
Notes agent ready. Notes are saved in /path/to/notes.json
Type 'exit' to quit.

You: Remember that Mina's birthday is March 3
  [tool] add_note {text=Mina's birthday is March 3, tags=[birthday]}
         -> Saved note #1 [birthday] Mina's birthday is March 3 (2026-12-03)
Assistant: Got it! Saved Mina's birthday on March 3.

You: What birthdays are coming up?
  [tool] get_current_time {}
         -> Wednesday, 2026-12-03 10:00 (Asia/Seoul)
  [tool] search_notes {query=birthday}
         -> #1 [birthday] Mina's birthday is March 3 (2026-12-03)
Assistant: Mina's birthday is on March 3 — about 3 months away.

You: Delete the note about Mina
  [tool] search_notes {query=Mina}
         -> #1 [birthday] Mina's birthday is March 3 (2026-12-03)
  [tool] delete_note {id=1}
  [confirm] Delete note #1 [birthday] Mina's birthday is March 3 (2026-12-03)? (yes/no): yes
         -> Deleted note #1.
Assistant: Done — Mina's birthday note has been deleted.

You: exit
```

## Things to try

| Ask | What to watch |
|---|---|
| `Remember that Mina's birthday is March 3` | `add_note`: the model picks the tags |
| `Dad's birthday is Dec 12 and the dentist is Friday at 10am` | Two `add_note` calls in one turn |
| `Show me all my notes` | `list_notes` (everything) |
| `What do I know about Mina?` | `search_notes` (specific lookup) |
| `What birthdays are coming up?` | `search_notes` + `get_current_time`, model reasons about dates |
| `Delete the note about the dentist` | Chaining: search → delete → you confirm |
| Same, but answer `no` | The note stays; the model is told you declined |
| Restart the program, `Show my notes` | Notes persist across sessions in `notes.json` |

## Architecture

```
NotesAgent        — main loop: reads stdin, calls Gemini, executes tools, prints reply
  NoteTools       — tool definitions (sent to model) + tool execution (runs in Java)
    NoteStore     — persistence: reads/writes notes.json with atomic rename
  Note            — record: id, text, tags, createdAt
```

The agent loop runs up to 10 rounds per turn. Each round the model either returns a text reply (done) or requests one or more tool calls (execute and loop again).

Destructive operations (`delete_note`) require explicit user confirmation via a console prompt — the model cannot bypass this check.

## Tests

```bash
cd agent-core
mvn test
```