package com.example.notes;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class NoteStore {
    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private final Path file;
    private final List<Note> notes;

    public NoteStore(Path file) {
        this.file = file;
        this.notes = load(file);
    }

    public Note add(String text, List<String> tags) {
        int nextId = notes.stream().mapToInt(Note::id).max().orElse(0) + 1;
        String now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString();
        Note note = new Note(nextId, text.trim(), normalize(tags), now);
        notes.add(note);
        save();
        return note;
    }

    public List<Note> list(String tag) {
        if (tag == null || tag.isBlank()) return List.copyOf(notes);
        String wanted = tag.trim().toLowerCase(Locale.ROOT);
        return notes.stream().filter(n -> n.tags().contains(wanted)).toList();
    }

    public List<Note> search(String query) {
        String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        return notes.stream()
                .filter(n -> {
                    String haystack = (n.text() + " " + String.join(" ", n.tags())).toLowerCase(Locale.ROOT);
                    return Arrays.stream(words).allMatch(haystack::contains);
                })
                .toList();
    }

    public Optional<Note> get(int id) {
        return notes.stream().filter(n -> n.id() == id).findFirst();
    }

    public boolean delete(int id) {
        boolean removed = notes.removeIf(n -> n.id() == id);
        if (removed) save();
        return removed;
    }

    private static List<String> normalize(List<String> tags) {
        if (tags == null) return List.of();
        return tags.stream()
                .map(t -> t.trim().toLowerCase(Locale.ROOT))
                .filter(t -> !t.isEmpty())
                .distinct()
                .toList();
    }

    private static List<Note> load(Path file) {
        if (!Files.exists(file)) return new ArrayList<>();
        try {
            return new ArrayList<>(JSON.readValue(Files.readString(file), new TypeReference<List<Note>>() {}));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + file, e);
        }
    }

    /** Write to a temp file first, then replace: a crash mid-write can't corrupt notes.json. */
    private void save() {
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            JSON.writeValue(tmp.toFile(), notes);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save " + file, e);
        }
    }
}
