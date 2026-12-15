package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;

class LearningActivityFactoryTest {

    @Test
    void parsesWellFormedQuizText() {
        Quiz quiz = LearningActivityFactory.createQuiz("sorting", """
                1. Which sort is stable?
                A) Merge sort
                B) Heap sort
                C) Selection sort
                D) Quick sort
                Answer: A

                Question 2: What is binary search's worst-case complexity?
                A. O(1)
                B. O(log n)
                C. O(n)
                Correct answer - (B) O(log n)
                """);

        assertEquals("sorting", quiz.topic());
        assertEquals(2, quiz.size());
        assertEquals(List.of("A", "B"), quiz.correctAnswers());
        assertTrue(quiz.questions().get(0).contains("A) Merge sort"));
        assertTrue(quiz.questions().get(1).contains("B) O(log n)"));
    }

    @Test
    void skipsQuestionsWithNoAnswerOrFewerThanTwoOptions() {
        Quiz quiz = LearningActivityFactory.createQuiz("sorting", """
                1. Valid first question?
                A) Yes
                B) No
                Answer: A

                2. Missing answer?
                A) One
                B) Two

                3. Only one option?
                A) Alone
                Answer: A

                4. Valid final question?
                A) Left
                B) Right
                Answer: B
                """);

        assertEquals(2, quiz.size());
        assertEquals(List.of("A", "B"), quiz.correctAnswers());
        assertTrue(quiz.questions().get(0).startsWith("Valid first question?"));
        assertTrue(quiz.questions().get(1).startsWith("Valid final question?"));
    }

    @Test
    void quizParserThrowsWhenNoCompleteQuestionExists() {
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createQuiz("sorting", null));
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createQuiz("sorting", """
                        1. No answer
                        A) One
                        B) Two
                        """));
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createQuiz("sorting", """
                        1. Answer is not an available option
                        A) One
                        B) Two
                        Answer: C
                        """));
    }

    @Test
    void parsesSingleDayAndDayRangeMilestones() {
        StudyPlan plan = LearningActivityFactory.createStudyPlan("recursion", """
                Day 1: Review base cases
                Days 2-3: Trace recursive calls
                and draw the call stack
                """);

        assertEquals("recursion", plan.topic());
        assertEquals(List.of(
                "Day 1: Review base cases",
                "Days 2-3: Trace recursive calls; and draw the call stack"), plan.milestones());
        assertEquals(3, plan.durationDays());
    }

    @Test
    void planDurationUsesLargestDayRatherThanLineOrder() {
        StudyPlan plan = LearningActivityFactory.createStudyPlan("graphs", """
                Days 4-5: Practice traversals
                Day 2: Review representations
                """);

        assertEquals(5, plan.durationDays());
        assertEquals(List.of(
                "Days 4-5: Practice traversals",
                "Day 2: Review representations"), plan.milestones());
    }

    @Test
    void zeroAndNegativeDaysAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createStudyPlan("recursion", "Day 0: Invalid"));
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createStudyPlan("recursion", "Day -1: Invalid"));
    }

    @Test
    void reversedDayRangeIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createStudyPlan("recursion", "Days 3-2: Invalid range"));
    }

    @Test
    void studyPlanParserThrowsWhenNoMilestoneExists() {
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createStudyPlan("recursion", null));
        assertThrows(IllegalArgumentException.class,
                () -> LearningActivityFactory.createStudyPlan("recursion", "Review recursion sometime."));
    }

    @Test
    void studyPlanFormatCapsMilestonesAtTen() {
        assertTrue(LearningActivityFactory.studyPlanFormat(1).contains("exactly 1 milestones"));
        assertTrue(LearningActivityFactory.studyPlanFormat(3).contains("exactly 3 milestones"));
        assertTrue(LearningActivityFactory.studyPlanFormat(30).contains("between 3 and 10 milestones"));
        assertTrue(LearningActivityFactory.studyPlanFormat(30).contains("days 1 to 30"));
    }
}
