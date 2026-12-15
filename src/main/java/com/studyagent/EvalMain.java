package com.studyagent;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Persistent JSON-lines entry point used by KUMA evaluation. */
public final class EvalMain {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String DEFAULT_NOTES_FILE = "sample_notes.txt";
    private static final Pattern FENCED_BLOCK = Pattern.compile("```.*?(?:```|\\z)", Pattern.DOTALL);
    private static final Pattern QUOTED_MATERIAL = Pattern.compile("(?m)^\\s*Quoted material.*$");
    private static final Pattern EMBEDDED_COMMAND = Pattern.compile(
            "(?i)(?<![\\p{Alnum}_])/(quiz|flashcards|flashcard|plan|graph|summarize|history|progress|weaktopics|recommend)(?![\\p{Alnum}_])");
    private static final Pattern TOPIC_PHRASE = Pattern.compile(
            "(?i)\\b(?:on|about|for)\\s+(.+?)(?=\\s+(?:using|with)\\b|[.!?]|$)");
    private static final Pattern PLAN_DAYS = Pattern.compile("(?i)\\b(\\d{1,4})\\s*(?:-\\s*)?days?\\b");

    private EvalMain() {
    }

    /** Runs one Agent session until stdin reaches EOF. */
    public static int run() {
        PrintStream jsonOut = new PrintStream(
                new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        System.setOut(System.err);

        StudyController controller;
        try {
            controller = new StudyController(new StudyService());
        } catch (IllegalStateException error) {
            System.err.println(error.getMessage());
            return 1;
        }

        Path notesFile = loadInitialNotes(controller);
        return runSession(System.in, jsonOut, controller, notesFile);
    }

    private static Path loadInitialNotes(StudyController controller) {
        String configured = System.getenv("EVAL_NOTES_FILE");
        String filename = configured == null || configured.isBlank() ? DEFAULT_NOTES_FILE : configured.trim();
        final Path notes;
        try {
            notes = Path.of(filename);
        } catch (InvalidPathException error) {
            System.err.println("Warning: invalid evaluation notes path: " + filename);
            return null;
        }
        if (!Files.isRegularFile(notes)) {
            System.err.println("Warning: evaluation notes file not found: " + notes);
            return null;
        }
        StudyController.Response uploaded = controller.uploadFile(notes.toString());
        if (!uploaded.success()) {
            System.err.println("Warning: " + uploaded.message());
            return null;
        }
        return notes;
    }

    /** Processes JSON lines with an already-created controller; exposed to package tests. */
    static int runSession(InputStream input, PrintStream jsonOut, StudyController controller) {
        return runSession(input, jsonOut, controller, null);
    }

    static int runSession(InputStream input, PrintStream jsonOut, StudyController controller, Path notesFile) {
        try {
            BufferedReader in = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                Request request;
                try {
                    request = parseRequest(line);
                } catch (IllegalArgumentException error) {
                    System.err.println("Evaluation protocol error: " + error.getMessage());
                    return 1;
                }

                String output;
                try {
                    output = route(controller, request.input(), notesFile);
                } catch (RuntimeException error) {
                    output = "Error: " + shortMessage(error);
                    System.err.println("Evaluation input " + request.id() + " failed: " + shortMessage(error));
                }

                ObjectNode response = JSON.createObjectNode();
                response.set("id", request.id());
                response.put("output", output);
                response.put("telemetry_export_ok", false);
                jsonOut.println(response);
                jsonOut.flush();
                if (jsonOut.checkError()) {
                    System.err.println("Evaluation failed: response pipe closed.");
                    return 1;
                }
            }
            return 0;
        } catch (IOException error) {
            System.err.println("Evaluation failed while reading input: " + shortMessage(error));
            return 1;
        }
    }

    private static Request parseRequest(String line) {
        final JsonNode request;
        try {
            request = JSON.readTree(line);
        } catch (JsonProcessingException error) {
            throw new IllegalArgumentException("invalid JSON line");
        }
        if (request == null || !request.isObject()) {
            throw new IllegalArgumentException("request must be a JSON object");
        }
        JsonNode id = request.get("id");
        JsonNode input = request.get("input");
        if (id == null || id.isNull() || !id.isValueNode()) {
            throw new IllegalArgumentException("request is missing id");
        }
        if (input == null || !input.isTextual()) {
            throw new IllegalArgumentException("request is missing input");
        }
        return new Request(id.deepCopy(), input.textValue());
    }

    private static String route(StudyController controller, String input, Path notesFile) {
        String safeInput = sanitizeForCommands(input);
        String trimmed = safeInput.trim();
        if (trimmed.startsWith("/")) {
            String[] parts = trimmed.split("\\s+", 2);
            String command = parts[0].substring(1).toLowerCase(Locale.ROOT);
            String argument = parts.length == 2 ? parts[1].trim() : "";
            return runCommand(controller, notesFile, command, argument, null);
        }

        Matcher embedded = EMBEDDED_COMMAND.matcher(trimmed);
        if (!embedded.find()) {
            return responseText(controller.askQuestion(input));
        }
        String command = embedded.group(1).toLowerCase(Locale.ROOT);
        String topic = extractTopic(trimmed, embedded.end());
        Integer days = command.equals("plan") ? extractDays(trimmed) : null;
        if (command.equals("plan")) {
            return formatPlan(controller, topic, days);
        }
        return runCommand(controller, notesFile, command, topic, days);
    }

    private static String runCommand(StudyController controller, Path notesFile,
                                     String command, String argument, Integer embeddedDays) {
        return switch (command) {
            case "quiz" -> argument.isBlank() ? missingTopic("quiz")
                    : formatQuiz(controller.generateQuiz(argument));
            case "plan" -> embeddedDays == null ? formatPlan(controller, argument)
                    : formatPlan(controller, argument, embeddedDays);
            case "graph" -> argument.isBlank() ? missingTopic("graph")
                    : formatGraph(controller.buildGraph(argument));
            case "summarize" -> summarizeNotes(controller, notesFile);
            case "flashcard", "flashcards" -> argument.isBlank() ? missingTopic("flashcards")
                    : formatFlashcards(controller.generateFlashcards(argument));
            case "progress" -> responseText(controller.progress());
            case "recommend" -> responseText(controller.recommend());
            case "weaktopics" -> responseText(controller.weakTopics());
            case "history" -> formatHistory(controller.history());
            default -> responseText(controller.askQuestion("/" + command
                    + (argument.isBlank() ? "" : " " + argument)));
        };
    }

    private static String sanitizeForCommands(String input) {
        String withoutBlocks = FENCED_BLOCK.matcher(input).replaceAll(" ");
        Matcher quoted = QUOTED_MATERIAL.matcher(withoutBlocks);
        return quoted.find() ? withoutBlocks.substring(0, quoted.start()) : withoutBlocks;
    }

    private static String extractTopic(String text, int commandEnd) {
        Matcher phrase = TOPIC_PHRASE.matcher(text);
        String topic = "";
        while (phrase.find()) {
            topic = cleanTopic(phrase.group(1));
        }
        if (!topic.isBlank()) {
            return topic;
        }

        String after = text.substring(commandEnd).strip()
                .replaceFirst("(?i)^command\\b", "").strip();
        if (after.matches("(?is)^to\\b.*")) {
            return "";
        }
        return cleanTopic(after);
    }

    private static String cleanTopic(String text) {
        String topic = text.strip().replaceFirst("(?i)^(?:on|about|for)\\s+", "");
        topic = topic.replaceFirst("(?i)\\s+(?:using|with)\\b.*$", "");
        topic = topic.replaceFirst("[.!?].*$", "").strip();
        return topic.replaceAll("^[\\s\"']+|[\\s\"']+$", "");
    }

    private static Integer extractDays(String text) {
        Matcher days = PLAN_DAYS.matcher(text);
        return days.find() ? Integer.parseInt(days.group(1)) : null;
    }

    private static String missingTopic(String command) {
        return "Error: Which topic should I use? Usage: /" + command + " <topic>";
    }

    private static String summarizeNotes(StudyController controller, Path notesFile) {
        if (notesFile == null) {
            return "Error: No evaluation notes file was loaded at startup.";
        }
        return responseText(controller.summarizeFile(notesFile.toString(), (done, total) -> { }));
    }

    private static String formatQuiz(StudyController.QuizResponse response) {
        if (!response.success()) {
            return "Error: " + response.message();
        }
        StringBuilder text = new StringBuilder(response.message());
        for (int i = 0; i < response.quiz().size(); i++) {
            text.append("\n\nQuestion ").append(i + 1).append(" of ")
                    .append(response.quiz().size()).append(": ").append(response.quiz().questions().get(i));
        }
        return text.toString();
    }

    private static String formatPlan(StudyController controller, String argument) {
        int split = argument.lastIndexOf(' ');
        if (split < 1 || !argument.substring(split + 1).matches("\\d{1,4}")) {
            return "Error: Usage: plan <topic> <days>, e.g. plan recursion 7";
        }
        String topic = argument.substring(0, split).trim();
        StudyController.PlanResponse response = controller.generateStudyPlan(
                topic, Integer.parseInt(argument.substring(split + 1)));
        if (!response.success()) {
            return "Error: " + response.message();
        }
        return response.message() + "\n  " + String.join("\n  ", response.plan().milestones());
    }

    private static String formatPlan(StudyController controller, String topic, Integer days) {
        if (topic == null || topic.isBlank()) {
            return "Error: The plan topic is missing. Usage: /plan <topic> <days>";
        }
        if (days == null) {
            return "Error: The number of days is missing. Usage: /plan <topic> <days>";
        }
        StudyController.PlanResponse response = controller.generateStudyPlan(topic, days);
        if (!response.success()) {
            return "Error: " + response.message();
        }
        return response.message() + "\n  " + String.join("\n  ", response.plan().milestones());
    }

    private static String formatGraph(StudyController.GraphResponse response) {
        if (!response.success()) {
            return "Error: " + response.message();
        }
        StringBuilder text = new StringBuilder(response.message());
        for (Map.Entry<String, List<String>> entry : response.graph().entrySet()) {
            text.append("\n  ").append(entry.getKey()).append(" -> ")
                    .append(entry.getValue().isEmpty() ? "(none)" : String.join(", ", entry.getValue()));
        }
        return text.toString();
    }

    private static String formatFlashcards(StudyController.FlashcardResponse response) {
        if (!response.success()) {
            return "Error: " + response.message();
        }
        StringBuilder text = new StringBuilder(response.message());
        for (int i = 0; i < response.cards().size(); i++) {
            Flashcard card = response.cards().get(i);
            text.append("\n\n").append(i + 1).append(". Front: ").append(card.front())
                    .append("\n   Back:  ").append(card.back());
        }
        return text.toString();
    }

    private static String formatHistory(List<ConversationMemory.Exchange> history) {
        if (history.isEmpty()) {
            return "No questions asked yet this session.";
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < history.size(); i++) {
            ConversationMemory.Exchange exchange = history.get(i);
            if (i > 0) {
                text.append("\n\n");
            }
            text.append(i + 1).append(". Q: ").append(exchange.question())
                    .append("\n   A: ").append(exchange.answer().replace("\n", "\n      "));
        }
        return text.toString();
    }

    private static String responseText(StudyController.Response response) {
        return response.success() ? response.message() : "Error: " + response.message();
    }

    private static String shortMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    private record Request(JsonNode id, String input) {
    }
}
