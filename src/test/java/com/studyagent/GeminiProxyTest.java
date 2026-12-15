package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class GeminiProxyTest {

    @Test
    void retriesRetryableFailureThenSucceeds() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        GeminiProxy proxy = new GeminiProxy(prompt -> {
            if (calls.incrementAndGet() == 1) {
                throw new GeminiClient.ApiException(503, "temporarily unavailable");
            }
            return "fixed answer";
        });

        assertEquals("fixed answer", proxy.generate("prompt"));
        assertEquals(2, calls.get());
    }

    @Test
    void doesNotRetryNonRetryableApiError() {
        AtomicInteger calls = new AtomicInteger();
        GeminiClient.ApiException failure = new GeminiClient.ApiException(400, "bad request");
        GeminiProxy proxy = new GeminiProxy(prompt -> {
            calls.incrementAndGet();
            throw failure;
        });

        GeminiClient.ApiException thrown = assertThrows(
                GeminiClient.ApiException.class, () -> proxy.generate("prompt"));

        assertSame(failure, thrown);
        assertEquals(1, calls.get());
    }

    @Test
    void repeatedPromptReturnsCachedAnswerWithoutCallingClientAgain() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        GeminiProxy proxy = new GeminiProxy(prompt -> {
            calls.incrementAndGet();
            return "fixed answer";
        });

        assertEquals("fixed answer", proxy.generate("same prompt"));
        assertEquals("fixed answer", proxy.generate("same prompt"));
        assertEquals(1, calls.get());
    }
}
