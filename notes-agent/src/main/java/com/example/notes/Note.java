package com.example.notes;

import java.util.List;

public record Note(int id, String text, List<String> tags, String createdAt) {

    public String display() {
        String tagPart = tags.isEmpty() ? "" : "[" + String.join(", ", tags) + "] ";
        return "#" + id + " " + tagPart + text + " (" + createdAt.substring(0, 10) + ")";
    }
}
