package iti.iwish.client.features.chat.secret.ui;

import iti.iwish.client.features.chat.secret.model.SecretChat;
import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Message;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

final class SecretChatSamples {
    static final ChatUser YOU = new ChatUser("1", "you", "You");
    private static final ChatUser MAYA = new ChatUser("2", "maya", "Maya Adel");
    private static final ChatUser OMAR = new ChatUser("3", "omar", "Omar Nabil");
    private static final ChatUser SARA = new ChatUser("4", "sara", "Sara Hany");

    private SecretChatSamples() {}

    static List<SecretChat> chats() {
        return List.of(
                new SecretChat("10", "Film camera", MAYA, List.of(OMAR, SARA)),
                new SecretChat("11", "Headphones", OMAR, List.of(SARA)),
                new SecretChat("12", "Sketchbook set", SARA, List.of(MAYA)));
    }

    static Function<String, CompletableFuture<List<Message>>> loader() {
        Map<String, List<Message>> history = history();
        Set<String> failOnce = new HashSet<>(Set.of("11"));
        return chatId -> CompletableFuture.supplyAsync(() -> {
            if (failOnce.remove(chatId)) throw new IllegalStateException("Sample failure");
            return history.getOrDefault(chatId, List.of());
        }, CompletableFuture.delayedExecutor(600, TimeUnit.MILLISECONDS));
    }

    private static Map<String, List<Message>> history() {
        Instant now = Instant.now();
        return Map.of(
                "10", List.of(
                        new Message("1", "10", OMAR, "I can cover half of the camera.", now.minus(Duration.ofDays(1))),
                        new Message("2", "10", YOU, "Great, I will add 500 EGP.", now.minus(Duration.ofHours(3))),
                        new Message("3", "10", SARA, "Count me in. Let's keep it quiet until Friday.", now.minus(Duration.ofHours(1)))),
                "11", List.of(
                        new Message("4", "11", SARA, "Black or white headphones?", now.minus(Duration.ofHours(5)))));
    }
}
