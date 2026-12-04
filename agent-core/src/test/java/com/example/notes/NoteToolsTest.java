package com.example.notes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NoteToolsTest {

    @TempDir
    Path dir;

    @Test
    void deleteOnlyHappensWhenTheUserSaysYes() {
        NoteStore store = new NoteStore(dir.resolve("notes.json"));
        store.add("Dentist Friday 10am", List.of("health"));

        // The user answers "no": the note must stay, whatever the model asked for.
        NoteTools saysNo = new NoteTools(store, question -> false);
        assertTrue(saysNo.execute("delete_note", Map.of("id", 1)).contains("NOT deleted"));
        assertEquals(1, store.list(null).size());

        // The user answers "yes": now it is deleted.
        NoteTools saysYes = new NoteTools(store, question -> true);
        assertEquals("Deleted note #1.", saysYes.execute("delete_note", Map.of("id", 1)));
        assertEquals(0, store.list(null).size());
    }

    @Test
    void deletingAMissingNoteIsAnError() {
        NoteTools tools = new NoteTools(new NoteStore(dir.resolve("notes.json")), question -> true);
        assertThrows(IllegalArgumentException.class, () -> tools.execute("delete_note", Map.of("id", 99)));
    }

    @Test
    void addNoteValidatesInput() {
        NoteTools tools = new NoteTools(new NoteStore(dir.resolve("notes.json")), question -> true);

        assertTrue(tools.execute("add_note", Map.of("text", "Buy milk", "tags", List.of("shopping")))
                .startsWith("Saved note #1 [shopping] Buy milk"));
        assertThrows(IllegalArgumentException.class, () -> tools.execute("add_note", Map.of("text", " ")));
        assertThrows(IllegalArgumentException.class, () -> tools.execute("add_note", Map.of("text", "x".repeat(1001))));
        assertThrows(IllegalArgumentException.class,
                () -> tools.execute("add_note", Map.of("text", "x", "tags", List.of("a", "b", "c", "d", "e", "f"))));
        assertThrows(IllegalArgumentException.class, () -> tools.execute("delete_note", Map.of("id", "1; DROP")));
    }

    @Test
    void searchAndListReturnReadableText() {
        NoteTools tools = new NoteTools(new NoteStore(dir.resolve("notes.json")), question -> true);
        assertEquals("No notes found.", tools.execute("list_notes", Map.of()));
        tools.execute("add_note", Map.of("text", "Mina's birthday is March 3", "tags", List.of("birthday")));

        assertTrue(tools.execute("search_notes", Map.of("query", "mina")).startsWith("#1 [birthday] Mina's birthday"));
        assertEquals("No matching notes.", tools.execute("search_notes", Map.of("query", "dentist")));
    }

    @Test
    void unknownToolIsRejected() {
        NoteTools tools = new NoteTools(new NoteStore(dir.resolve("notes.json")), question -> true);
        assertThrows(IllegalArgumentException.class, () -> tools.execute("delete_all_notes", Map.of()));
    }
}
