package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

class KnowledgeGraphTest {

    @Test
    void newGraphIsEmpty() {
        KnowledgeGraph graph = graphWithReply("unused");

        assertEquals(Map.of(), graph.getGraph());
        assertEquals(0, graph.edgeCount());
    }

    @Test
    void buildGraphAddsUndirectedEdgesAndRelatedOnlyConcepts() throws Exception {
        KnowledgeGraph graph = graphWithReply("""
                Recursion: Base case, Call stack
                Base case: Termination
                """);

        Map<String, List<String>> result = graph.buildGraph("Recursion");

        assertEquals(List.of("Base case", "Call stack"), result.get("Recursion"));
        assertEquals(List.of("Recursion", "Termination"), result.get("Base case"));
        assertEquals(List.of("Recursion"), result.get("Call stack"));
        assertEquals(List.of("Base case"), result.get("Termination"));
        assertEquals(3, graph.edgeCount());
    }

    @Test
    void duplicateConceptsAndEdgesAreIgnoredCaseInsensitively() throws Exception {
        KnowledgeGraph graph = graphWithReply("""
                Recursion: Base Case, base case, Call Stack
                base case: RECURSION
                CALL STACK: recursion
                """);

        Map<String, List<String>> result = graph.buildGraph("Recursion");

        assertEquals(List.of("Recursion", "Base Case", "Call Stack"), List.copyOf(result.keySet()));
        assertEquals(List.of("Base Case", "Call Stack"), result.get("Recursion"));
        assertEquals(List.of("Recursion"), result.get("Base Case"));
        assertEquals(List.of("Recursion"), result.get("Call Stack"));
        assertEquals(2, graph.edgeCount());
    }

    @Test
    void blankTopicIsRejectedBeforeCallingModel() {
        AtomicInteger calls = new AtomicInteger();
        KnowledgeGraph graph = new KnowledgeGraph(new LLMFacade(prompt -> {
            calls.incrementAndGet();
            return "unused";
        }));

        assertThrows(IllegalArgumentException.class, () -> graph.buildGraph(null));
        assertThrows(IllegalArgumentException.class, () -> graph.buildGraph("  \t"));
        assertEquals(0, calls.get());
    }

    @Test
    void replyWithoutConnectionsThrowsAndLeavesGraphEmpty() {
        KnowledgeGraph graph = graphWithReply("""
                Recursion: none
                This line has no connection
                """);

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class, () -> graph.buildGraph("Recursion"));

        assertTrue(error.getMessage().contains("Could not find any related concepts"));
        assertEquals(Map.of(), graph.getGraph());
        assertEquals(0, graph.edgeCount());
    }

    @Test
    void modelInterruptionIsPropagated() {
        KnowledgeGraph graph = new KnowledgeGraph(new LLMFacade(prompt -> {
            throw new InterruptedException("cancelled");
        }));

        InterruptedException error = assertThrows(
                InterruptedException.class, () -> graph.buildGraph("Recursion"));

        assertEquals("cancelled", error.getMessage());
    }

    @Test
    void returnedGraphAndAdjacencyListsAreReadOnly() throws Exception {
        KnowledgeGraph graph = graphWithReply("Recursion: Base case");
        Map<String, List<String>> result = graph.buildGraph("Recursion");

        assertThrows(UnsupportedOperationException.class,
                () -> result.put("New", List.of()));
        assertThrows(UnsupportedOperationException.class,
                () -> result.get("Recursion").add("New"));
    }

    private static KnowledgeGraph graphWithReply(String reply) {
        return new KnowledgeGraph(new LLMFacade(prompt -> reply));
    }
}
