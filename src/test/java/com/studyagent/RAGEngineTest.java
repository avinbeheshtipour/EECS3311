package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.util.List;

class RAGEngineTest {

    @Test
    void indexChunksParagraphsAndNormalizesWhitespace() {
        RAGEngine engine = new RAGEngine();

        engine.index("First sentence. Second   sentence.\n\nThird   paragraph.");

        assertEquals(List.of(
                "First sentence. Second sentence.",
                "Third paragraph."), engine.chunks());
    }

    @Test
    void indexStartsANewChunkBeforeExceedingTargetSize() {
        RAGEngine engine = new RAGEngine();
        String firstSentence = "Alpha " + "x".repeat(480) + ".";
        String secondSentence = "Beta " + "y".repeat(30) + ".";

        engine.index(firstSentence + " " + secondSentence);

        assertEquals(List.of(firstSentence, secondSentence), engine.chunks());
    }

    @Test
    void retrieveRanksChunkMatchingMostQueryKeywordsFirst() {
        RAGEngine engine = new RAGEngine();
        engine.index("Arrays provide constant-time indexed access.\n\n"
                + "Binary search finds values in a sorted array in logarithmic time.\n\n"
                + "Linked lists connect nodes with pointers.");

        List<String> result = engine.retrieve("How does binary search use a sorted array?");

        assertEquals("Binary search finds values in a sorted array in logarithmic time.", result.get(0));
    }

    @Test
    void retrieveReturnsAtMostThreeChunksAndKeepsDocumentOrderForTies() {
        RAGEngine engine = new RAGEngine();
        engine.index("Graph alpha.\n\nGraph beta.\n\nGraph gamma.\n\nGraph delta.");

        List<String> result = engine.retrieve("graph");

        assertEquals(List.of("Graph alpha.", "Graph beta.", "Graph gamma."), result);
    }

    @Test
    void retrieveFromEmptyKnowledgeBaseReturnsEmptyList() {
        assertEquals(List.of(), new RAGEngine().retrieve("recursion"));
    }

    @Test
    void nullBlankAndStopWordOnlyQueriesReturnEmptyList() {
        RAGEngine engine = new RAGEngine();
        engine.index("Recursion uses a base case.");

        assertEquals(List.of(), engine.retrieve(null));
        assertEquals(List.of(), engine.retrieve("  \t"));
        assertEquals(List.of(), engine.retrieve("the and with"));
    }

    @Test
    void blankMaterialIsIgnoredAndClearRemovesIndexedChunks() {
        RAGEngine engine = new RAGEngine();
        engine.index((String) null);
        engine.index("  \n");
        engine.index(new Chunk("empty", "  ", "notes.txt"));
        engine.index(new Chunk("one", "Base cases stop recursion.", "notes.txt"));

        assertEquals(List.of("Base cases stop recursion."), engine.chunks());

        List<String> snapshot = engine.chunks();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add("changed"));
        engine.clear();

        assertEquals(List.of(), engine.chunks());
        assertEquals(List.of("Base cases stop recursion."), snapshot);
    }
}
