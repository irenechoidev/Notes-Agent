package com.example.notes;

import com.google.genai.Client;
import com.google.genai.types.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

public class NotesAgent {

    private static final String MODEL = "gemini-3.5-flash-lite";
    private static final int MAX_TOOL_ROUNDS = 10;
    private static final Path NOTES_FILE = Path.of("notes.json");

    private static final String SYSTEM_PROMPT = """
            You are a personal notes assistant. Use the tools to save, find, list and delete notes.
            - When the user tells you something worth remembering, save it with add_note.
            - Answer questions about the user's notes ONLY from what the tools return; never invent notes.
            - To delete a note you don't know the id of, use search_notes first.
            - Use get_current_time for anything about today, dates or "upcoming".
            Keep answers short.
            """;

    private final Client client;
    private final NoteTools tools;
    private final List<Content> history = new ArrayList<>();
    private final GenerateContentConfig config;

    NotesAgent(Client client, NoteTools tools) {
        this.client = client;
        this.tools = tools;
        this.config = GenerateContentConfig.builder()
                .systemInstruction(Content.builder()
                        .parts(List.of(Part.builder().text(SYSTEM_PROMPT).build()))
                        .build())
                .tools(List.of(Tool.builder()
                        .functionDeclarations(NoteTools.ALL)
                        .build()))
                .build();
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        NoteTools noteTools = new NoteTools(new NoteStore(NOTES_FILE), question -> {
            System.out.print("  [confirm] " + question + " (yes/no): ");
            return scanner.hasNextLine() && scanner.nextLine().trim().equalsIgnoreCase("yes");
        });
        NotesAgent agent = new NotesAgent(
                new Client.Builder().apiKey(System.getenv("GEMINI_API_KEY")).build(),
                noteTools);

        System.out.println("Notes agent ready. Notes are saved in " + NOTES_FILE.toAbsolutePath());
        System.out.println("Type 'exit' to quit.");

        while (true) {
            System.out.print("\nYou: ");
            if (!scanner.hasNextLine()) break;
            String userInput = scanner.nextLine().trim();
            if (userInput.equalsIgnoreCase("exit")) break;
            if (userInput.isEmpty()) continue;

            try {
                System.out.println("\nAssistant: " + agent.chat(userInput));
            } catch (Exception e) {
                System.out.println("\n[API error] " + e.getMessage());
            }
        }
    }

    /** One user turn: add the message, run the loop, roll back the history if the API fails. */
    String chat(String userInput) {
        int sizeBefore = history.size();
        history.add(Content.builder()
                .role("user")
                .parts(List.of(Part.builder().text(userInput).build()))
                .build());
        try {
            return runAgentLoop();
        } catch (RuntimeException e) {
            history.subList(sizeBefore, history.size()).clear(); // keep the history valid
            throw e;
        }
    }

    /** THE AGENT LOOP: call model, check for function calls, execute, repeat until text reply. */
    private String runAgentLoop() {
        for (int round = 1; round <= MAX_TOOL_ROUNDS; round++) {
            GenerateContentResponse response = client.models.generateContent(MODEL, history, config);

            List<Candidate> candidates = response.candidates().orElse(List.of());
            if (candidates.isEmpty()) throw new RuntimeException("No candidates in response");
            Content modelContent = candidates.get(0).content()
                    .orElseThrow(() -> new RuntimeException("Empty response from model"));
            history.add(modelContent);                                        // save model turn

            List<Part> parts = modelContent.parts().orElse(List.of());
            List<Part> fnCallParts = parts.stream()
                    .filter(p -> p.functionCall().isPresent())
                    .toList();

            if (fnCallParts.isEmpty()) {                                      // text reply -> done
                return parts.stream()
                        .filter(p -> p.text().isPresent())
                        .map(p -> p.text().get())
                        .reduce("", String::concat)
                        .trim();
            }

            List<Part> responseParts = new ArrayList<>();                     // run every tool
            for (Part part : fnCallParts) {
                responseParts.add(executeTool(part.functionCall().get()));
            }
            history.add(Content.builder()                                     // send all results back
                    .role("user")
                    .parts(responseParts)
                    .build());
        }
        return "(Stopped: too many tool calls in one turn.)";
    }

    private Part executeTool(FunctionCall fc) {
        String name = fc.name().orElse("");
        Map<String, Object> input = fc.args().orElse(Map.of());
        System.out.println("  [tool] " + name + " " + input);

        Map<String, Object> responseData = Map.of();
        try {
            String output = tools.execute(name, input);
            System.out.println("         -> " + output.replace("\n", "\n            "));
            responseData = Map.of("output", output);
        } catch (RuntimeException e) {
            System.out.println("         -> failed: " + e.getMessage());
            responseData = Map.of("error", e.getMessage());
        }

        return Part.builder()
                .functionResponse(FunctionResponse.builder()
                        .name(name)
                        .response(responseData)
                        .build())
                .build();
    }
}