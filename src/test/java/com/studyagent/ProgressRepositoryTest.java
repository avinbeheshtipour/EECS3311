package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class ProgressRepositoryTest {

    @Test
    void emptyRepositoryReportsNoProgress() {
        ProgressRepository progress = new ProgressRepository();

        assertEquals("No progress yet. Take a quiz or review flashcards to start tracking.",
                progress.getProgressSummary());
        assertTrue(progress.quizResults().isEmpty());
        assertTrue(progress.flashcardResults().isEmpty());
    }

    @Test
    void savesQuizResultsAndUsesTheirActualLengthsForOverallAccuracy() {
        ProgressRepository progress = new ProgressRepository();

        progress.saveQuizResult("arrays", 2, 2);
        progress.saveQuizResult("graphs", 1, 3);

        assertEquals(2, progress.quizResults().size());
        assertEquals(2, progress.quizResults().get(0).total());
        assertEquals(3, progress.quizResults().get(1).total());
        assertTrue(progress.getProgressSummary().contains("arrays: 2/2 correct (100%)"));
        assertTrue(progress.getProgressSummary().contains("graphs: 1/3 correct (33%)"));
        assertTrue(progress.getProgressSummary().contains("Overall: 60%"));
    }

    @Test
    void savesFlashcardResultsAndCalculatesWeightedAccuracy() {
        ProgressRepository progress = new ProgressRepository();

        progress.saveFlashcardResult("sorting", 2, 4);
        progress.saveFlashcardResult("trees", 2, 2);

        assertEquals(2, progress.flashcardResults().size());
        assertTrue(progress.getProgressSummary().contains("sorting: 2/4 correct (50%)"));
        assertTrue(progress.getProgressSummary().contains("trees: 2/2 correct (100%)"));
        assertTrue(progress.getProgressSummary().contains("Overall: 67%"));
    }

    @Test
    void zeroOrNegativeTotalsAreIgnored() {
        ProgressRepository progress = new ProgressRepository();

        progress.saveQuizResult("empty quiz", 0, 0);
        progress.saveQuizResult("invalid quiz", 1, -1);
        progress.saveFlashcardResult("empty deck", 0, 0);
        progress.saveFlashcardResult("invalid deck", 1, -1);

        assertTrue(progress.quizResults().isEmpty());
        assertTrue(progress.flashcardResults().isEmpty());
        assertEquals("No progress yet. Take a quiz or review flashcards to start tracking.",
                progress.getProgressSummary());
    }

    @Test
    void impossibleCorrectCountsAreClampedToValidRange() {
        ProgressRepository progress = new ProgressRepository();

        progress.saveQuizResult("negative quiz", -1, 4);
        progress.saveQuizResult("high quiz", 6, 4);
        progress.saveFlashcardResult("negative cards", -2, 3);
        progress.saveFlashcardResult("high cards", 5, 3);

        assertEquals(0, progress.quizResults().get(0).score());
        assertEquals(4, progress.quizResults().get(1).score());
        assertEquals(0, progress.flashcardResults().get(0).correct());
        assertEquals(3, progress.flashcardResults().get(1).correct());
    }

    @Test
    void weakTopicsAreOrderedFromLowestToHighestAccuracy() {
        ProgressRepository progress = new ProgressRepository();
        progress.saveQuizResult("Arrays", 3, 4);
        progress.saveQuizResult("Trees", 1, 4);
        progress.saveFlashcardResult("Graphs", 1, 2);
        RecommendationService recommendations = new RecommendationService(
                progress, new LLMFacade(prompt -> "fixed recommendation"));

        List<String> topics = new ArrayList<>(recommendations.getAllTopicStats().keySet());

        assertEquals(List.of("Trees", "Graphs", "Arrays"), topics);
        assertEquals(List.of("25%", "50%", "75%"),
                new ArrayList<>(recommendations.getAllTopicStats().values()));
    }
}
