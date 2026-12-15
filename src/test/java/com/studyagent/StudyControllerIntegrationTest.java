package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class StudyControllerIntegrationTest {

    private static final String QUIZ_TEXT = """
            1. Which sorting algorithm divides and merges arrays?
            A) Merge sort
            B) Insertion sort
            C) Bubble sort
            Answer: A

            2. What is insertion sort's worst-case time?
            A) O(1)
            B) O(n^2)
            C) O(log n)
            Answer: B

            3. Which algorithm commonly chooses a pivot?
            A) Merge sort
            B) Insertion sort
            C) Quick sort
            Answer: C
            """;

    @Test
    void uploadedNotesFlowThroughQuestionQuizSubmissionAndProgress() {
        List<String> prompts = new ArrayList<>();
        LLMClient fake = prompt -> {
            prompts.add(prompt);
            return prompt.contains("exactly 5 multiple-choice questions")
                    ? QUIZ_TEXT
                    : "Binary search requires a sorted array.";
        };
        StudyController controller = new StudyController(
                new StudyService(new RAGEngine(), new LLMFacade(fake)));

        StudyController.Response upload = controller.uploadFile(
                Path.of("sample_notes.txt").toAbsolutePath().toString());
        StudyController.Response answer = controller.askQuestion("What does binary search require?");

        assertTrue(upload.success(), upload.message());
        assertEquals("Binary search requires a sorted array.", answer.message());
        assertTrue(prompts.get(0).contains("Use the following context:"));
        assertTrue(prompts.get(0).contains("Binary search finds a target value in a sorted array"));

        StudyController.QuizResponse generated = controller.generateQuiz("sorting algorithms");
        assertTrue(generated.success(), generated.message());
        assertEquals(3, generated.quiz().size());

        StudyController.Response submitted = controller.submitQuiz(
                generated.quiz(), List.of("A", "A", "C"));
        assertEquals("You scored 2/3.\nQuestion 2: correct answer B, you answered A", submitted.message());

        StudyController.Response progress = controller.progress();
        StudyController.Response weakTopics = controller.weakTopics();
        assertTrue(progress.message().contains("sorting algorithms: 2/3 correct (67%)"));
        assertTrue(progress.message().contains("Overall: 67%"));
        assertEquals("Topic accuracy (weakest first):\n  sorting algorithms: 67% correct",
                weakTopics.message());
    }
}
