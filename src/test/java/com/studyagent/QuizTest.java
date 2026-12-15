package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.util.List;

class QuizTest {

    @Test
    void gradesAllCorrectAnswers() {
        Quiz quiz = quiz();

        assertEquals(3, quiz.grade(List.of("A", "B", "C")));
        assertEquals(3, quiz.userScore());
    }

    @Test
    void gradesAllWrongAnswers() {
        Quiz quiz = quiz();

        assertEquals(0, quiz.grade(List.of("D", "D", "D")));
        assertEquals(0, quiz.userScore());
    }

    @Test
    void gradesPartialAnswers() {
        Quiz quiz = quiz();

        assertEquals(2, quiz.grade(List.of("A", "D", "C")));
        assertEquals(2, quiz.userScore());
    }

    @Test
    void missingAnswersCountAsWrongAndExtraAnswersAreIgnored() {
        Quiz shortAnswers = quiz();
        Quiz extraAnswers = quiz();

        assertEquals(1, shortAnswers.grade(List.of("A")));
        assertEquals(3, extraAnswers.grade(List.of("A", "B", "C", "D")));
    }

    @Test
    void answerComparisonIgnoresCaseAndSurroundingWhitespace() {
        Quiz quiz = quiz();

        assertEquals(3, quiz.grade(List.of(" a ", "b\t", "  c")));
    }

    @Test
    void constructorRejectsWrongNumberOfCorrectAnswers() {
        assertThrows(IllegalArgumentException.class,
                () -> new Quiz("sorting", List.of("Q1", "Q2"), List.of("A")));
    }

    private static Quiz quiz() {
        return new Quiz("sorting", List.of("Q1", "Q2", "Q3"), List.of("A", "B", "C"));
    }
}
