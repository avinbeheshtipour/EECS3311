package com.studyagent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.InvalidPathException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExportServiceTest {

    @Test
    void markdownExportAddsExtensionAndWritesExactUtf8Content(@TempDir Path tempDir) throws Exception {
        ExportService service = new ExportService();
        String content = "# Study plan\n\n- Récursion ≤ O(n)\n";

        Path exported = service.exportToMarkdown(content, tempDir.resolve("plan").toString());

        assertEquals(tempDir.resolve("plan.md").toAbsolutePath(), exported);
        assertEquals(content, Files.readString(exported));
    }

    @Test
    void markdownExportDoesNotDuplicateExistingExtension(@TempDir Path tempDir) throws Exception {
        ExportService service = new ExportService();
        Path requested = tempDir.resolve("notes.MD");

        Path exported = service.exportToMarkdown("notes", requested.toString());

        assertEquals(requested.toAbsolutePath(), exported);
        assertTrue(Files.exists(exported));
    }

    @Test
    void blankFilenameIsRejected() {
        ExportService service = new ExportService();

        assertThrows(IllegalArgumentException.class, () -> service.exportToMarkdown("content", null));
        assertThrows(IllegalArgumentException.class, () -> service.exportToMarkdown("content", "   "));
    }

    @Test
    void invalidPathIsRejected() {
        ExportService service = new ExportService();

        assertThrows(InvalidPathException.class, () -> service.exportToMarkdown("content", "bad\0name"));
    }

    @Test
    void controllerRejectsUnknownExportFormat() {
        StudyService service = new StudyService(new RAGEngine(), new LLMFacade(prompt -> "fixed"));

        StudyController.Response response = new StudyController(service).export("docx", "notes");

        assertFalse(response.success());
        assertEquals("Unknown format \"docx\". Use md or pdf.", response.message());
    }

    @Test
    void controllerReturnsErrorResponseForInvalidExportPath() {
        StudyService service = new StudyService(new RAGEngine(), new LLMFacade(prompt -> "fixed"));
        service.getProgressSummary();

        StudyController.Response response = new StudyController(service).export("md", "bad\0name");

        assertFalse(response.success());
        assertFalse(response.message().isBlank());
    }
}
