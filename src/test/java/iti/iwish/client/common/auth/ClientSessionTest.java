package iti.iwish.client.common.auth;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClientSessionTest {
    private final SessionUser user=new SessionUser("1","sara","sara@example.test","Sara");
    @Test void profileNameUpdateKeepsSessionAndRejectsStaleOrDifferentUser() {
        var session=new ClientSession("http://localhost:9000");
        session.establish(session.serverUrl(),"a".repeat(43),Instant.now().plusSeconds(60),user);
        long revision=session.revision();
        assertFalse(session.updateUserIfCurrent(revision,new SessionUser("2","other",null,"Other")));
        assertTrue(session.updateUserIfCurrent(revision,new SessionUser("1","sara","sara@example.test","Sara New")));
        assertEquals(revision,session.revision());
        assertEquals("Sara New",session.user().orElseThrow().displayName());
        session.clear();
        assertFalse(session.updateUserIfCurrent(revision,user));
    }
    @Test void canonicalizesOriginsAndClearsOnRealOriginChanges() {
        var session=new ClientSession("HTTP://LOCALHOST:80/");
        assertEquals("http://localhost",session.serverUrl());
        session.establish("http://localhost/","a".repeat(43),Instant.now().plusSeconds(60),user);
        session.setServerUrl("http://LOCALHOST:80");
        assertTrue(session.token().isPresent());
        session.setServerUrl("http://localhost:9000");
        assertTrue(session.token().isEmpty()); assertTrue(session.user().isEmpty());
        for(String origin:new String[]{"ftp://host","https://user:secret@host","https://host/path","https://host?x=1","http://localhost:0"}) {
            assertThrows(IllegalArgumentException.class,()->new ClientSession(origin));
        }
    }
    @Test void rejectsStaleLoginAndDoesNotClearNewerSessionOnOldUnauthorizedResponse() {
        var session=new ClientSession("http://localhost:9000");long revision=session.revision();
        session.clear();
        assertFalse(session.establishIfUnchanged(revision,session.serverUrl(),"a".repeat(43),Instant.now().plusSeconds(60),user));
        session.establish(session.serverUrl(),"b".repeat(43),Instant.now().plusSeconds(60),user);
        assertFalse(session.clearIfToken("a".repeat(43)));
        assertFalse(session.clearIfToken("http://other:9000","b".repeat(43)));
        assertTrue(session.token().isPresent());
        assertFalse(session.snapshot().orElseThrow().toString().contains("b".repeat(43)));
        assertThrows(IllegalArgumentException.class,()->session.establish(session.serverUrl(),"x".repeat(43),Instant.now().minusSeconds(1),user));
    }
    @org.junit.jupiter.api.Test
    void invalidationNotifiesOutsideLockAndDoesNotAffectNewerSession() {
        var state = new ClientSession("http://localhost:9000");
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        state.setOnInvalidated(() -> {
            org.junit.jupiter.api.Assertions.assertFalse(Thread.holdsLock(state));
            calls.incrementAndGet();
        });
        var user = new SessionUser("1", "sara", "sara@example.test", "Sara");
        state.establish(state.serverUrl(), "a".repeat(43), java.time.Instant.now().plusSeconds(60), user);
        org.junit.jupiter.api.Assertions.assertFalse(state.clearIfToken("b".repeat(43)));
        org.junit.jupiter.api.Assertions.assertEquals(0, calls.get());
        state.setServerUrl("http://localhost:9001");
        org.junit.jupiter.api.Assertions.assertEquals(1, calls.get());
        org.junit.jupiter.api.Assertions.assertTrue(state.snapshot().isEmpty());
        state.clear();
        org.junit.jupiter.api.Assertions.assertEquals(1, calls.get());
    }
}
