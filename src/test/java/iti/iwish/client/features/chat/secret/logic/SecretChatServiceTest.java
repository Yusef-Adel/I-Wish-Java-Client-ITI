package iti.iwish.client.features.chat.secret.logic;

import iti.iwish.client.common.http.ApiException;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SecretChatServiceTest {
    @Test
    void explainsTheContractRefusals() {
        assertTrue(SecretChatService.openError(new CompletionException(new ApiException(403, "FORBIDDEN", "x")))
                .contains("owner never can"));
        assertEquals("This wish item is no longer available.",
                SecretChatService.openError(new ApiException(404, "NOT_FOUND", "x")));
        assertTrue(SecretChatService.openError(new java.io.IOException("down")).startsWith("Can't reach the server"));
    }
}
