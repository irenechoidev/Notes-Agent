package com.example.notes;

import com.google.genai.types.FunctionDeclaration;
import com.google.genai.types.Schema;
import com.google.genai.types.Type;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * The agent's tools. Each one = a definition the model sees + Java code that runs.
 * The tools validate input, then call NoteStore. Business logic stays in NoteStore.
 *
 * Permission levels:
 *   read        -> list_notes, search_notes, get_current_time (always allowed)
 *   write       -> add_note (allowed, with limits)
 *   destructive -> delete_note (only after the USER confirms, checked here in code)
 */
public class NoteTools {
    private static final int MAX_TEXT_LENGTH = 1000;
    private static final int MAX_TAGS = 5;
    private static final int MAX_RESULTS = 50;

    private final NoteStore store;
    private final Predicate<String> askUser; // shows a yes/no question, returns true for "yes"

    public NoteTools(NoteStore store, Predicate<String> askUser) {
        this.store = store;
        this.askUser = askUser;
    }

    // ---------- 1. Definitions sent to the model ----------

    public static final List<FunctionDeclaration> ALL = List.of(
            fd("add_note",
                    "Save a new note. Choose 1-3 short lowercase tags that describe it (e.g. 'birthday', 'work').",
                    Map.of(
                            "text", Schema.builder().type(Type.Known.STRING)
                                    .description("The note text").build(),
                            "tags", Schema.builder().type(Type.Known.ARRAY)
                                    .items(Schema.builder().type(Type.Known.STRING).build())
                                    .description("Short lowercase tags").build()),
                    List.of("text")),
            fd("list_notes",
                    "List all saved notes, or only the notes with one tag. Use when the user wants to see "
                            + "everything or a whole category.",
                    Map.of("tag", Schema.builder().type(Type.Known.STRING)
                            .description("Optional tag to filter by").build()),
                    List.of()),
            fd("search_notes",
                    "Find notes whose text or tags contain all the given words. Use to look up specific "
                            + "information, or to find a note's id before deleting it.",
                    Map.of("query", Schema.builder().type(Type.Known.STRING)
                            .description("One or more words, e.g. 'dentist'").build()),
                    List.of("query")),
            fd("delete_note",
                    "Delete one note by id. The app itself asks the user to confirm, so do not ask for "
                            + "confirmation yourself. If you don't know the id, use search_notes first.",
                    Map.of("id", Schema.builder().type(Type.Known.INTEGER)
                            .description("The note id, e.g. 3").build()),
                    List.of("id")),
            fd("get_current_time",
                    "Get the current date and time. Use for anything about today, dates or 'upcoming'.",
                    Map.of("timezone", Schema.builder().type(Type.Known.STRING)
                            .description("Optional IANA time zone, e.g. 'Asia/Seoul'").build()),
                    List.of()));

    private static FunctionDeclaration fd(String name, String description,
            Map<String, Schema> properties, List<String> required) {
        return FunctionDeclaration.builder()
                .name(name)
                .description(description)
                .parameters(Schema.builder()
                        .type(Type.Known.OBJECT)
                        .properties(properties)
                        .required(required)
                        .build())
                .build();
    }

    // ---------- 2. Code that runs when the model asks ----------

    public String execute(String toolName, Map<String, Object> input) {
        return switch (toolName) {
            case "add_note" -> addNote(input);
            case "list_notes" -> listNotes(input);
            case "search_notes" -> searchNotes(input);
            case "delete_note" -> deleteNote(input);
            case "get_current_time" -> getCurrentTime(input);
            default -> throw new IllegalArgumentException("Unknown tool: " + toolName);
        };
    }

    private String addNote(Map<String, Object> input) {
        String text = requireString(input, "text");
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("Note is too long (max " + MAX_TEXT_LENGTH + " characters)");
        }
        List<String> tags = optionalStringList(input, "tags");
        if (tags.size() > MAX_TAGS) {
            throw new IllegalArgumentException("Too many tags (max " + MAX_TAGS + ")");
        }
        Note note = store.add(text, tags);
        return "Saved note " + note.display();
    }

    private String listNotes(Map<String, Object> input) {
        Object tag = input.get("tag");
        return format(store.list(tag == null ? null : tag.toString()), "No notes found.");
    }

    private String searchNotes(Map<String, Object> input) {
        return format(store.search(requireString(input, "query")), "No matching notes.");
    }

    private String deleteNote(Map<String, Object> input) {
        int id = requireInt(input, "id");
        Optional<Note> note = store.get(id);
        if (note.isEmpty()) {
            throw new IllegalArgumentException("There is no note #" + id);
        }
        // THE GUARDRAIL: the code asks the human. The model cannot skip this step.
        boolean confirmed = askUser.test("Delete note " + note.get().display() + "?");
        if (!confirmed) {
            return "The user said no. Note #" + id + " was NOT deleted.";
        }
        store.delete(id);
        return "Deleted note #" + id + ".";
    }

    private String getCurrentTime(Map<String, Object> input) {
        Object tz = input.get("timezone");
        ZoneId zone;
        try {
            zone = (tz == null || tz.toString().isBlank()) ? ZoneId.systemDefault() : ZoneId.of(tz.toString());
        } catch (Exception e) {
            throw new IllegalArgumentException("Unknown time zone: " + tz);
        }
        return ZonedDateTime.now(zone).format(DateTimeFormatter.ofPattern("EEEE, yyyy-MM-dd HH:mm")) + " (" + zone + ")";
    }

    // ---------- Helpers: validate untrusted input from the model ----------

    private static String format(List<Note> notes, String emptyMessage) {
        if (notes.isEmpty()) return emptyMessage;
        StringBuilder sb = new StringBuilder();
        notes.stream().limit(MAX_RESULTS).forEach(n -> sb.append(n.display()).append('\n'));
        if (notes.size() > MAX_RESULTS) sb.append("... and ").append(notes.size() - MAX_RESULTS).append(" more");
        return sb.toString().trim();
    }

    private static String requireString(Map<String, Object> input, String key) {
        if (!(input.get(key) instanceof String s) || s.isBlank()) {
            throw new IllegalArgumentException("'" + key + "' must be a non-empty string");
        }
        return s;
    }

    private static int requireInt(Map<String, Object> input, String key) {
        Object value = input.get(key);
        if (value instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue())) {
            return n.intValue();
        }
        throw new IllegalArgumentException("'" + key + "' must be a whole number");
    }

    private static List<String> optionalStringList(Map<String, Object> input, String key) {
        Object value = input.get(key);
        if (value == null) return List.of();
        if (!(value instanceof List<?> list) || !list.stream().allMatch(v -> v instanceof String)) {
            throw new IllegalArgumentException("'" + key + "' must be a list of strings");
        }
        return list.stream().map(Object::toString).toList();
    }
}