package iti.iwish.client.features.chat.preview;

import iti.iwish.client.features.chat.shared.model.ChatUser;
import iti.iwish.client.features.chat.shared.model.Message;
import java.time.Duration;
import java.time.Instant;

/** DEVELOPER PREVIEW ONLY: fictional secret gift chat history for ChatPreviewServer. */
final class SecretChatSamples {
    static final ChatUser OMAR = ChatPreviewServer.OMAR;
    static final ChatUser SARA = new ChatUser("3", "sara", "Sara Mostafa");
    /** The preview user's own wish item: joining its secret chat is refused (403). */
    static final String OWN_ITEM = "7";
    /** A friend's item with no chat yet: joining creates one (201). */
    static final String NEW_ITEM = "40";

    @FunctionalInterface
    interface Adder {
        Message add(String conversationId, ChatUser sender, String body, Instant at);
    }

    private SecretChatSamples() {}

    static void seed(Adder add, ChatUser you, Instant now) {
        add.add("17", OMAR, "I can cover half of the camera.", now.minus(Duration.ofDays(1)));
        add.add("17", you, "Great, I will add 500 EGP.", now.minus(Duration.ofHours(3)));
        add.add("17", SARA, "Count me in. Let's keep it quiet until Friday ✨", now.minus(Duration.ofHours(1)));
        add.add("21", SARA, "Black or white headphones?", now.minus(Duration.ofHours(5)));
    }
}
