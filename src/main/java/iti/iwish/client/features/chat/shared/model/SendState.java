package iti.iwish.client.features.chat.shared.model;

/** State of a message that is not saved on the server yet. */
public enum SendState {
    SENDING("Sending…"),
    FAILED("Not sent");

    private final String label;

    SendState(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
