package iti.iwish.client.features.chat.shared.data;

import iti.iwish.client.features.chat.shared.model.PendingMessage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class OutboxFileTest {
    @TempDir Path folder;

    @Test
    void savesAndLoadsInOrderWithoutAnyToken() throws Exception {
        OutboxFile file = new OutboxFile(folder.resolve("outbox-1.json"));
        List<PendingMessage> messages = List.of(
                new PendingMessage("15", "a-1", "First ✨", "2026-12-21T10:00:00Z"),
                new PendingMessage("16", "b-2", "سلام\nline two", "2026-12-21T10:00:01Z"));
        file.save(messages);

        assertEquals(messages, file.load());
        String json = Files.readString(file.path());
        assertFalse(json.toLowerCase().contains("token"), "The outbox must never hold the session token");
        assertTrue(json.contains("clientMessageId"));
    }

    @Test
    void emptyListDeletesTheFileAndMissingFileIsEmpty() {
        OutboxFile file = new OutboxFile(folder.resolve("outbox-2.json"));
        assertEquals(List.of(), file.load());
        file.save(List.of(new PendingMessage("15", "a", "hi", "2026-12-21T10:00:00Z")));
        assertTrue(Files.exists(file.path()));
        file.save(List.of());
        assertFalse(Files.exists(file.path()));
    }

    @Test
    void brokenFileOrBadEntriesAreIgnored() throws Exception {
        Path path = folder.resolve("outbox-3.json");
        Files.writeString(path, "not json");
        assertEquals(List.of(), new OutboxFile(path).load());
        Files.writeString(path, "[{\"conversationId\":\"../x\",\"clientMessageId\":\"a\",\"body\":\"hi\",\"createdAt\":\"x\"},"
                + "{\"conversationId\":\"15\",\"clientMessageId\":\"c\",\"body\":\"hi\",\"createdAt\":\"yesterday\"},"
                + "{\"conversationId\":\"15\",\"clientMessageId\":\"b\",\"body\":\"ok\",\"createdAt\":\"2026-12-21T10:00:00Z\"}]");
        List<PendingMessage> loaded = new OutboxFile(path).load();
        assertEquals(1, loaded.size());
        assertEquals("b", loaded.get(0).clientMessageId());
    }

    @Test
    void defaultFileIsPerUserUnderHome() {
        Path path = OutboxFile.forUser("42").path();
        assertEquals("outbox-42.json", path.getFileName().toString());
        assertEquals(".iwish", path.getParent().getFileName().toString());
        assertThrows(IllegalArgumentException.class, () -> OutboxFile.forUser("../1"));
    }
}
