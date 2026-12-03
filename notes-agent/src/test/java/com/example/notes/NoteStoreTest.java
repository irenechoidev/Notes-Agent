package com.example.notes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NoteStoreTest {

    @TempDir
    Path dir;

    @Test
    void addAssignsIdsAndNormalizesTags() {
        NoteStore store = new NoteStore(dir.resolve("notes.json"));
        Note first = store.add("Mina's birthday is March 3", List.of(" Birthday ", "birthday", "friends"));
        Note second = store.add("Dentist Friday 10am", List.of());

        assertEquals(1, first.id());
        assertEquals(2, second.id());
        assertEquals(List.of("birthday", "friends"), first.tags());
    }

    @Test
    void notesSurviveARestart() {
        Path file = dir.resolve("notes.json");
        new NoteStore(file).add("Buy milk", List.of("shopping"));

        NoteStore reopened = new NoteStore(file);
        assertEquals(1, reopened.list(null).size());
        assertEquals("Buy milk", reopened.list(null).get(0).text());
        assertEquals(2, reopened.add("Buy eggs", List.of()).id()); // ids keep counting
    }

    @Test
    void searchMatchesAllWordsInTextOrTags() {
        NoteStore store = new NoteStore(dir.resolve("notes.json"));
        store.add("Mina's birthday is March 3", List.of("birthday"));
        store.add("Dad's birthday is December 12", List.of("birthday", "family"));
        store.add("Dentist Friday 10am", List.of("health"));

        assertEquals(2, store.search("BIRTHDAY").size());
        assertEquals(1, store.search("birthday family").size());
        assertEquals(0, store.search("birthday dentist").size());
    }

    @Test
    void listFiltersByTagAndDeleteRemoves() {
        NoteStore store = new NoteStore(dir.resolve("notes.json"));
        store.add("A", List.of("work"));
        Note b = store.add("B", List.of("home"));

        assertEquals(1, store.list("Work").size());
        assertTrue(store.delete(b.id()));
        assertFalse(store.delete(b.id()));
        assertEquals(1, store.list(null).size());
    }
}
