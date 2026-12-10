package iti.iwish.client.features.chat;

import com.google.gson.JsonParser;
import java.net.http.HttpResponse;

/**
 * Safe, displayable chat error. When Youssef's common/http/ApiException reaches Dev,
 * replace this class with it: the parsing rules are the same.
 */
public class ChatApiException extends RuntimeException {
    private final int status;
    private final String code;

    public ChatApiException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() { return status; }
    public String code() { return code; }

    static ChatApiException fromResponse(HttpResponse<String> response) {
        try {
            var error = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("error");
            String code = error.get("code").getAsString();
            String message = error.get("message").getAsString();
            if (code.matches("[A-Z][A-Z0-9_]{0,63}") && !message.isBlank() && message.length() <= 500) {
                return new ChatApiException(response.statusCode(), code, message);
            }
        } catch (RuntimeException ignored) {
            // Not the contract envelope (proxy page, other app): fall through to a generic message.
        }
        return new ChatApiException(response.statusCode(), "UNEXPECTED_RESPONSE",
                "The server returned an unexpected response (HTTP " + response.statusCode() + ").");
    }
}
