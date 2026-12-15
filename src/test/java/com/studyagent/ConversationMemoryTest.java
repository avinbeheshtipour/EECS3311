package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.util.List;

class ConversationMemoryTest {

    @Test
    void returnsExchangesInInsertionOrder() {
        ConversationMemory memory = new ConversationMemory();

        memory.add("first question", "first answer");
        memory.add("second question", "second answer");

        assertEquals(List.of(
                new ConversationMemory.Exchange("first question", "first answer"),
                new ConversationMemory.Exchange("second question", "second answer")),
                memory.getHistory());
    }

    @Test
    void exceedingLimitDropsTheOldestExchange() {
        ConversationMemory memory = new ConversationMemory();
        for (int i = 0; i <= ConversationMemory.MAX_ENTRIES; i++) {
            memory.add("question " + i, "answer " + i);
        }

        List<ConversationMemory.Exchange> history = memory.getHistory();

        assertEquals(ConversationMemory.MAX_ENTRIES, history.size());
        assertEquals("question 1", history.get(0).question());
        assertEquals("question " + ConversationMemory.MAX_ENTRIES,
                history.get(history.size() - 1).question());
    }

    @Test
    void returnedHistoryIsAnUnmodifiableSnapshot() {
        ConversationMemory memory = new ConversationMemory();
        memory.add("first", "answer");
        List<ConversationMemory.Exchange> snapshot = memory.getHistory();

        memory.add("second", "answer");

        assertEquals(1, snapshot.size());
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(new ConversationMemory.Exchange("third", "answer")));
        assertEquals(2, memory.getHistory().size());
    }
}
