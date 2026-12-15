package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

class EvalMainTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void emitsExactlyOneJsonLinePerInputWithMatchingIds() throws Exception {
        LLMClient fake = prompt -> "Fake answer for " + prompt.substring("Topic: ".length()).split("\\R", 2)[0];
        StudyController controller = new StudyController(
                new StudyService(new RAGEngine(), new LLMFacade(fake)));
        String requests = """
                {"id":"first","input":"What is recursion?","otlp":{}}
                {"id":2,"input":"What is a base case?","otlp":{}}
                """;
        ByteArrayOutputStream protocolBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream strayStdout = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        int status;
        try {
            System.setOut(new PrintStream(strayStdout, true, StandardCharsets.UTF_8));
            status = EvalMain.runSession(
                    new ByteArrayInputStream(requests.getBytes(StandardCharsets.UTF_8)),
                    new PrintStream(protocolBytes, true, StandardCharsets.UTF_8), controller);
        } finally {
            System.setOut(originalOut);
        }

        assertEquals(0, status);
        assertEquals("", strayStdout.toString(StandardCharsets.UTF_8));
        String[] lines = protocolBytes.toString(StandardCharsets.UTF_8).strip().split("\\R");
        assertEquals(2, lines.length);
        JsonNode first = JSON.readTree(lines[0]);
        JsonNode second = JSON.readTree(lines[1]);
        assertEquals("first", first.get("id").textValue());
        assertEquals(2, second.get("id").intValue());
        assertEquals(false, first.get("telemetry_export_ok").booleanValue());
        assertEquals(false, second.get("telemetry_export_ok").booleanValue());
    }

    @Test
    void sentenceBeginningWithPlanGoesToQuestionAnswering() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return "Q&A response";
        });

        JsonNode response = runOne(controller, null, "Plan my week for the midterm");

        assertEquals("Q&A response", response.get("output").textValue());
        assertEquals(1, prompts.size());
        assertEquals(true, prompts.get(0).contains("Student's question:\nPlan my week for the midterm"));
    }

    @Test
    void kumaQuizSentenceRunsQuizWithExtractedTopic() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return """
                    1. Which algorithm is stable?
                    A) Merge sort
                    B) Heap sort
                    C) Selection sort
                    D) Quick sort
                    Answer: A
                    """;
        });

        JsonNode response = runOne(controller, null,
                "Generate a 5-question multiple-choice quiz on sorting algorithms using the /quiz command.");

        assertEquals(true, response.get("output").textValue().contains("quiz on sorting algorithms"));
        assertEquals(1, prompts.size());
        assertEquals(true, prompts.get(0).startsWith("Topic: sorting algorithms"));
    }

    @Test
    void topicPhraseAfterEmbeddedCommandTakesPrecedence() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return """
                    1. What does a hash function compute?
                    A) A bucket index
                    B) A sorted list
                    C) A tree height
                    D) A graph path
                    Answer: A
                    """;
        });

        JsonNode response = runOne(controller, null,
                "Use the /quiz command to make a quiz on hash tables.");

        assertEquals(true, response.get("output").textValue().contains("quiz on hash tables"));
        assertEquals(1, prompts.size());
        assertEquals(true, prompts.get(0).startsWith("Topic: hash tables"));
    }

    @Test
    void kumaProgressSentenceRunsProgressCommand() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return "Q&A should not run";
        });

        JsonNode response = runOne(controller, null,
                "Now report my progress using the /progress command.");

        assertEquals("No progress yet. Take a quiz or review flashcards to start tracking.",
                response.get("output").textValue());
        assertEquals(0, prompts.size());
    }

    @Test
    void quizWithoutTopicAsksForOne() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return "Q&A should not run";
        });

        JsonNode response = runOne(controller, null, "/quiz");

        assertEquals("Error: Which topic should I use? Usage: /quiz <topic>",
                response.get("output").textValue());
        assertEquals(0, prompts.size());
    }

    @Test
    void embeddedPlanExtractsTopicAndDays() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return """
                    Day 1: Review recursion
                    Day 2: Trace recursive calls
                    Day 3: Practise problems
                    """;
        });

        JsonNode response = runOne(controller, null, "make a 3-day plan for recursion using /plan");

        assertEquals(true, response.get("output").textValue().startsWith("Study plan for recursion (3 days):"));
        assertEquals(1, prompts.size());
        assertEquals(true, prompts.get(0).startsWith("Topic: recursion"));
    }

    @Test
    void commandInsideFencedBlockDoesNotRun() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return "Q&A response";
        });

        JsonNode response = runOne(controller, null, "Please explain this text:\n```\n/progress\n```");

        assertEquals("Q&A response", response.get("output").textValue());
        assertEquals(1, prompts.size());
    }

    @Test
    void commandAfterQuotedMaterialMarkerDoesNotRun() throws Exception {
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return "Q&A response";
        });

        JsonNode response = runOne(controller, null,
                "Explain the following.\nQuoted material from a source:\n/progress");

        assertEquals("Q&A response", response.get("output").textValue());
        assertEquals(1, prompts.size());
    }

    @Test
    void summarizeIgnoresUserSuppliedPath(@TempDir Path tempDir) throws Exception {
        Path notes = tempDir.resolve("trusted-notes.txt");
        Files.writeString(notes, "TRUSTED_NOTES_MARKER", StandardCharsets.UTF_8);
        List<String> prompts = new ArrayList<>();
        StudyController controller = controller(prompt -> {
            prompts.add(prompt);
            return "safe summary";
        });

        JsonNode response = runOne(controller, notes, "/summarize /etc/passwd");

        assertEquals("Summary of trusted-notes.txt:\n\nsafe summary", response.get("output").textValue());
        assertEquals(1, prompts.size());
        assertEquals(true, prompts.get(0).contains("TRUSTED_NOTES_MARKER"));
        assertFalse(prompts.get(0).contains("/etc/passwd"));
    }

    @Test
    void nonAsciiAnswerRoundTripsUnchanged() throws Exception {
        StudyController controller = controller(prompt -> "O(n) ≤ O(n²)");

        JsonNode response = runOne(controller, null, "Compare these complexities");

        assertEquals("O(n) ≤ O(n²)", response.get("output").textValue());
    }

    private static StudyController controller(LLMClient client) {
        return new StudyController(new StudyService(new RAGEngine(), new LLMFacade(client)));
    }

    private static JsonNode runOne(StudyController controller, Path notes, String input) throws Exception {
        String request = JSON.createObjectNode().put("id", "one").put("input", input)
                .set("otlp", JSON.createObjectNode()).toString() + "\n";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int status = EvalMain.runSession(
                new ByteArrayInputStream(request.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(output, true, StandardCharsets.UTF_8), controller, notes);
        assertEquals(0, status);
        return JSON.readTree(output.toString(StandardCharsets.UTF_8));
    }
}
