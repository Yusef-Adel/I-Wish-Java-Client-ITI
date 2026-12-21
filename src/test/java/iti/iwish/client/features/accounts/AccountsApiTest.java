package iti.iwish.client.features.accounts;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import iti.iwish.client.common.auth.*;
import iti.iwish.client.common.http.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class AccountsApiTest {
    private HttpServer server;
    private ApiClient http;
    private AccountsApi api;
    private ClientSession session;
    private ExecutorService executor;
    private final AtomicReference<String> responseBody=new AtomicReference<>();
    private final AtomicReference<String> authorization=new AtomicReference<>();
    private final AtomicReference<String> requestBody=new AtomicReference<>();
    private final CountDownLatch requestStarted=new CountDownLatch(1);
    private final CountDownLatch releaseResponse=new CountDownLatch(1);
    private volatile boolean delay;
    private volatile int responseStatus=201;
    private static final SessionUser USER=new SessionUser("2","sara","sara@example.test","Sara");

    @BeforeEach void start() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        executor=Executors.newVirtualThreadPerTaskExecutor();server.setExecutor(executor);
        server.createContext("/api/",exchange->{
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            requestStarted.countDown();
            if(delay) try { releaseResponse.await(5,TimeUnit.SECONDS); } catch(InterruptedException interrupted){ Thread.currentThread().interrupt(); }
            byte[] body=responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(responseStatus,body.length);exchange.getResponseBody().write(body);exchange.close();
        });server.start();
        session=new ClientSession("http://127.0.0.1:"+server.getAddress().getPort());http=new ApiClient();api=new AccountsApi(http,session);
        responseBody.set("{\"token\":\""+"a".repeat(43)+"\",\"expiresAt\":\""+Instant.now().plusSeconds(3600)+"\",\"user\":{\"id\":\"2\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\"}}");
    }
    @AfterEach void stop(){releaseResponse.countDown();http.close();server.stop(0);executor.shutdownNow();}

    @Test void loginEstablishesOriginScopedMemorySession() throws Exception {
        assertEquals(USER,api.login("sara","long-password-123").get(5,TimeUnit.SECONDS));
        assertEquals("a".repeat(43),session.token().orElseThrow());assertNull(authorization.get());
    }
    @Test void registrationSendsExactBirthdateAndDoesNotEstablishSession() throws Exception {
        responseBody.set("{\"id\":\"2\",\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\"}");
        assertEquals(USER,api.register("sara","sara@example.test","Sara","long-password-123","2000-02-29").get(5,TimeUnit.SECONDS));
        assertEquals(JsonParser.parseString("{\"username\":\"sara\",\"email\":\"sara@example.test\",\"displayName\":\"Sara\",\"password\":\"long-password-123\",\"birthDate\":\"2000-02-29\"}"),JsonParser.parseString(requestBody.get()));
        assertTrue(session.token().isEmpty());
    }
    @Test void lateUnauthorizedCannotClearNewLogin() throws Exception {
        session.establish(session.serverUrl(),"a".repeat(43),Instant.now().plusSeconds(60),USER);
        delay=true;responseStatus=401;responseBody.set("{\"error\":{\"code\":\"UNAUTHENTICATED\",\"message\":\"Sign in again.\"}}");
        var pending=api.me();assertTrue(requestStarted.await(5,TimeUnit.SECONDS));
        session.establish(session.serverUrl(),"b".repeat(43),Instant.now().plusSeconds(60),USER);releaseResponse.countDown();
        assertThrows(ExecutionException.class,()->pending.get(5,TimeUnit.SECONDS));
        assertEquals("b".repeat(43),session.token().orElseThrow());assertEquals("Bearer "+"a".repeat(43),authorization.get());
    }
    @Test void staleLoginResponseCannotRestoreClearedSession() throws Exception {
        delay=true;var pending=api.login("sara","long-password-123");
        assertTrue(requestStarted.await(5,TimeUnit.SECONDS));session.clear();releaseResponse.countDown();
        assertThrows(ExecutionException.class,()->pending.get(5,TimeUnit.SECONDS));assertTrue(session.token().isEmpty());
    }
    @Test void logoutClearsLocalStateWhenRemoteRevocationFails() throws Exception {
        session.establish(session.serverUrl(),"a".repeat(43),Instant.now().plusSeconds(60),USER);
        responseStatus=503;responseBody.set("{\"error\":{\"code\":\"DATABASE_UNAVAILABLE\",\"message\":\"Database is unavailable.\"}}");
        var pending=api.logout();assertTrue(session.token().isEmpty());
        var failure=assertThrows(ExecutionException.class,()->pending.get(5,TimeUnit.SECONDS));
        assertInstanceOf(ApiException.class,failure.getCause());assertEquals(503,((ApiException)failure.getCause()).status());
    }
    @Test void malformedSuccessAndProxyErrorDoNotReflectRawBodies() throws Exception {
        responseBody.set("<html>private proxy diagnostic</html>");
        var failure=assertThrows(ExecutionException.class,()->api.login("sara","long-password-123").get(5,TimeUnit.SECONDS));
        assertInstanceOf(ApiException.class,failure.getCause());assertFalse(failure.getCause().getMessage().contains("private"));
        responseStatus=502;
        var proxy=assertThrows(ExecutionException.class,()->api.login("sara","long-password-123").get(5,TimeUnit.SECONDS));
        assertFalse(proxy.getCause().getMessage().contains("private"));
    }
}
