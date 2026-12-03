# Notes Agent


##  Things to try

| Ask | What to watch |
|---|---|
| `Remember that Mina's birthday is March 3` | `add_note`: the model picks the tags |
| `Dad's birthday is Dec 12 and the dentist is Friday at 10am` | **Two** `add_note` calls in one turn |
| `Show me all my notes` | `list_notes` (everything) |
| `What do I know about Mina?` | `search_notes` (specific) |
| `What birthdays are coming up?` | `search_notes` + `get_current_time`, then the model reasons about dates |
| `Delete the note about the dentist` | **Chaining**: search to find the id → delete → **you confirm** |
| Same, but answer `no` | The note stays; the model is told you declined |
| Restart the program, `Show my notes` | Notes **persist** in `notes.json` |






