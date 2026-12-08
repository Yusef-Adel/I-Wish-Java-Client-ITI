package iti.iwish.client.common.http;

import com.google.gson.JsonParser;
import java.net.http.HttpResponse;

/** A safe displayable contract error; raw response bodies are never reflected into the UI. */
public final class ApiException extends RuntimeException {
    private final int status;
    private final String code;
    public ApiException(int status,String code,String message) { super(message); this.status=status; this.code=code; }
    public int status() { return status; }
    public String code() { return code; }

    public static ApiException fromResponse(HttpResponse<String> response) {
        try {
            var error = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("error");
            var code = error.get("code"); var message = error.get("message");
            if (code.isJsonPrimitive() && code.getAsJsonPrimitive().isString()
                    && message.isJsonPrimitive() && message.getAsJsonPrimitive().isString()
                    && code.getAsString().matches("[A-Z][A-Z0-9_]{0,63}")
                    && !message.getAsString().isBlank() && message.getAsString().length() <= 500) {
                return new ApiException(response.statusCode(),code.getAsString(),message.getAsString());
            }
        } catch (RuntimeException ignored) { }
        return new ApiException(response.statusCode(),"UNEXPECTED_RESPONSE","The server returned an unexpected response (HTTP " + response.statusCode() + ").");
    }
}
