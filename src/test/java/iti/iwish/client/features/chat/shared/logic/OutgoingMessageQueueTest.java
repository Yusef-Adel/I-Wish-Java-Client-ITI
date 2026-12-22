package iti.iwish.client.features.chat.shared.logic;

import iti.iwish.client.features.chat.shared.data.OutboxFile;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class OutgoingMessageQueueTest {
    @TempDir Path folder;

    @Test
    void keepsFirstInFirstOutAndSavesEveryChange() {
        OutboxFile file = new OutboxFile(folder.resolve("outbox.json"));
        OutgoingMessageQueue queue = new OutgoingMessageQueue(file);
        PendingMessage first = queue.add("15", "one");
        PendingMessage second = queue.add("16", "two");
        queue.add("15", "three");

        assertEquals(first, queue.head());
        assertNotEquals(first.clientMessageId(), second.clientMessageId());
        assertEquals(3, file.load().size());

        assertTrue(queue.remove(first.clientMessageId()));
        assertFalse(queue.remove(first.clientMessageId()));
        assertEquals(second, queue.head());

        List<PendingMessage> dropped = queue.removeConversation("15");
        assertEquals(List.of("three"), dropped.stream().map(PendingMessage::body).toList());
        assertEquals(List.of(second), file.load());
    }

    @Test
    void reloadsWhatWasLeftLastTime() {
        OutboxFile file = new OutboxFile(folder.resolve("outbox.json"));
        PendingMessage left = new OutgoingMessageQueue(file).add("15", "still here");

        OutgoingMessageQueue reopened = new OutgoingMessageQueue(file);
        assertEquals(left, reopened.head());
        assertEquals(1, reopened.size());
    }

    @Test
    void aFullOrLockedDiskNeitherLosesNorDoublesTheMessage() throws Exception {
        Path notAFolder = java.nio.file.Files.writeString(folder.resolve("blocked"), "a file where the folder should be");
        OutgoingMessageQueue queue = new OutgoingMessageQueue(new OutboxFile(notAFolder.resolve("outbox.json")));
        PendingMessage message = queue.add("15", "still goes out");
        assertEquals(message, queue.head());
        assertEquals(1, queue.size());
        assertTrue(queue.remove(message.clientMessageId()));
        assertTrue(queue.isEmpty());
    }
}
