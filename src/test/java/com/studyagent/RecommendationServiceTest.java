package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class RecommendationServiceTest {

    @Test
    void controllerReturnsErrorResponseWhenThereAreNoResults() {
        List<String> prompts = new ArrayList<>();
        StudyService service = new StudyService(new RAGEngine(), new LLMFacade(prompt -> {
            prompts.add(prompt);
            return "unused";
        }));

        StudyController.Response response = new StudyController(service).recommend();

        assertFalse(response.success());
        assertEquals("No progress yet. Take a quiz or review flashcards so there's something"
                + " to base a recommendation on.", response.message());
        assertTrue(prompts.isEmpty());
    }

    @Test
    void recommendationUsesWeakestTopicAndItsRealAccuracy() throws Exception {
        ProgressRepository progress = new ProgressRepository();
        progress.saveQuizResult("Arrays", 3, 4);
        progress.saveQuizResult("Recursion", 1, 4);
        List<String> prompts = new ArrayList<>();
        RecommendationService service = new RecommendationService(progress, new LLMFacade(prompt -> {
            prompts.add(prompt);
            return "Trace one recursive example.";
        }));

        String result = service.recommend();

        assertEquals("Weakest topic: Recursion (25% correct)\n\nTrace one recursive example.", result);
        assertEquals(1, prompts.size());
        assertTrue(prompts.get(0).contains("Topic: Recursion"));
        assertTrue(prompts.get(0).contains("Overall: 25% correct"));
    }

    @Test
    void controllerConvertsRecommendationIoFailureToErrorResponse() {
        StudyService service = new StudyService(new RAGEngine(), new LLMFacade(prompt -> "unused")) {
            @Override
            public String getRecommendation() throws IOException {
                throw new IOException("offline");
            }
        };

        StudyController.Response response = new StudyController(service).recommend();

        assertFalse(response.success());
        assertEquals("Could not get a recommendation: offline", response.message());
    }
}
