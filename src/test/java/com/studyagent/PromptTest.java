package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PromptTest {

    @Test
    void missingOrBlankTopicThrows() {
        assertThrows(IllegalStateException.class, () -> Prompt.builder().build());
        assertThrows(IllegalStateException.class, () -> Prompt.builder().topic(null).build());
        assertThrows(IllegalStateException.class, () -> Prompt.builder().topic("   ").build());
    }

    @Test
    void blankOptionalFieldsAreLeftOut() {
        Prompt prompt = Prompt.builder()
                .topic("  recursion  ")
                .previousConversation("  ")
                .context("\t")
                .difficulty("")
                .instructions("   ")
                .untrustedQuotedMaterial("\n")
                .format(null)
                .build();

        assertEquals("recursion", prompt.topic());
        assertNull(prompt.previousConversation());
        assertNull(prompt.context());
        assertNull(prompt.difficulty());
        assertNull(prompt.instructions());
        assertNull(prompt.untrustedQuotedMaterial());
        assertNull(prompt.format());
        assertEquals("Topic: recursion", prompt.toText());
    }

    @Test
    void normalPromptSectionsAppearInBuilderDefinedOrder() {
        Prompt prompt = Prompt.builder()
                .topic("recursion")
                .previousConversation("User: What is a base case?")
                .context("A base case stops recursion.")
                .difficulty("beginner")
                .instructions("Use only the supplied material.")
                .format("bullet points")
                .build();

        String text = prompt.toText();
        int topic = text.indexOf("Topic: recursion");
        int conversation = text.indexOf("Previous conversation:");
        int context = text.indexOf("Use the following context:");
        int difficulty = text.indexOf("Pitch the answer at a beginner level.");
        int instructions = text.indexOf("Instructions:");
        int format = text.indexOf("Format the answer as: bullet points.");

        assertTrue(topic >= 0);
        assertTrue(topic < conversation);
        assertTrue(conversation < context);
        assertTrue(context < difficulty);
        assertTrue(difficulty < instructions);
        assertTrue(instructions < format);
    }
}
