package iti.iwish.client.features.connection;

import iti.iwish.client.common.http.ApiClient;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

class LiveServerTest {
    @Test void realClientReachesServerAndMysql() throws Exception {
        String origin = System.getProperty("iwish.liveServer");
        assumeTrue(origin != null, "Set -Diwish.liveServer=http://localhost:9000 to run the live check");
        try (var client = new ApiClient()) {
            var api = new ConnectionApi(client);
            assertTrue(api.check(origin).get(15,TimeUnit.SECONDS).connected());
            var ready = api.checkDatabase(origin).get(15,TimeUnit.SECONDS);
            assertTrue(ready.connected(),ready.message());
        }
    }
}
