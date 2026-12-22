package iti.iwish.client.features.chat.shared.data;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import iti.iwish.client.features.chat.shared.model.PendingMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Saves messages that are not sent yet to ~/.iwish/outbox-&lt;userId&gt;.json, so they survive a restart.
 * Only conversationId, clientMessageId, body and createdAt are written: never the session token.
 */
public class OutboxFile {
    private static final Gson GSON = new Gson();
    private final Path file;

    public OutboxFile(Path file) {
        this.file = file;
    }

    /** The default file for one signed-in user. */
    public static OutboxFile forUser(String userId) {
        ChatJson.requireId(userId);
        return new OutboxFile(Path.of(System.getProperty("user.home"), ".iwish", "outbox-" + userId + ".json"));
    }

    public Path path() {
        return file;
    }

    /** Pending messages in the order they were written. A missing or broken file means an empty outbox. */
    public List<PendingMessage> load() {
        if (!Files.exists(file)) return List.of();
        try {
            PendingMessage[] saved = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), PendingMessage[].class);
            if (saved == null) return List.of();
            List<PendingMessage> valid = new ArrayList<>();
            for (PendingMessage message : Arrays.asList(saved)) if (isValid(message)) valid.add(message);
            return valid;
        } catch (IOException | JsonParseException broken) {
            return List.of();
        }
    }

    /** Replaces the file with these messages; deletes it when the list is empty. */
    public void save(List<PendingMessage> messages) {
        try {
            if (messages.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temporary, GSON.toJson(messages), StandardCharsets.UTF_8);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot save unsent messages", failure);
        }
    }

    private static boolean isValid(PendingMessage message) {
        return message != null && ChatJson.isId(message.conversationId()) && message.clientMessageId() != null
                && message.body() != null && isInstant(message.createdAt());
    }

    private static boolean isInstant(String text) {
        try {
            return text != null && Instant.parse(text) != null;
        } catch (DateTimeParseException broken) {
            return false;
        }
    }
}
