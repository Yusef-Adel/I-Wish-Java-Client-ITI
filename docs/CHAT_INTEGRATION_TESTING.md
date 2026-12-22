# Chat integration testing (F10 direct chat, F11 secret chat, F12 Seen)

This guide is for the teammate who runs the chat end to end on a real MySQL database and reports back.
The chat was split into three slices. Each slice has one branch in each repository.

| Slice | Server branch | Client branch |
| --- | --- | --- |
| F10 direct chat + saved history | `feature/f10-direct-chat-server` (already in `Dev`) | `feature/direct-messaging` |
| F11 secret gift chat | `feature/f11-secret-chat-server` (already in `Dev`) | `feature/new-features-ui` |
| F12 Seen + read marks | `feature/f12-chat-seen-server` | `feature/chat-history-ui` |

The branches are stacked: F11 contains F10, and F12 contains F11. To test everything at once, use the
**F12 branch in both repositories**.

## 1. Database

MySQL 8.0.16+ (8.4 is fine). Use a test database you can throw away, never a shared one.

Run these in this order, once, as an admin user (server repository):

```bash
mysql -u YOUR_ADMIN_USER -p < database/schema.sql
mysql -u YOUR_ADMIN_USER -p < database/migrations/002_user_birth_date.sql
mysql -u YOUR_ADMIN_USER -p < database/migrations/003-wish-item-priority.sql
mysql -u YOUR_ADMIN_USER -p < database/migrations/004_message_seen.sql   # new: chat Seen
mysql -u YOUR_ADMIN_USER -p < database/migrations/005_user_profile.sql   # on the latest Dev: profile page
mysql -u YOUR_ADMIN_USER -p < database/dev-seed.sql
mysql -u YOUR_ADMIN_USER -p < database/friends-seed.sql
mysql -u YOUR_ADMIN_USER -p < database/dev-wishlist-seed.sql
```

If your database already has 002 and 003, run only `004_message_seen.sql`. Without 004, the Seen
endpoints fail and `SecretChatAndSeenIntegrationTest` fails.

Create the app user as described in `database/README.md`, then copy `config/database.env.example`
to `config/database.env` and fill in your URL, user and password. Never commit that file.

## 2. Server

```bash
git switch feature/f12-chat-seen-server
set -a; source config/database.env; set +a      # Windows: set the IWISH_DB_* variables in the terminal
IWISH_DB_INTEGRATION=true ./mvnw clean verify     # all tests, including the MySQL ones
./mvnw compile exec:java                          # starts on http://localhost:9000
```

Check `GET http://localhost:9000/api/ready` answers 200 before starting the clients.

## 3. Client

```bash
git switch feature/chat-history-ui
./mvnw clean verify
./mvnw "-Dtest=ChatUiSmokeTest,SecretChatUiSmokeTest,ChatWorstCaseUiTest" -Diwish.chatUiTest=true test   # chat UI checks, needs a desktop
./mvnw javafx:run                                  # one window per user
```

With the server running on a test database, two real chat screens can also be checked against it automatically.
It registers two new fictional accounts per test and leaves them there:

```bash
./mvnw -Dtest=ChatRealServerTest -Diwish.chatServerUrl=http://localhost:9000 test
```

The client connects to `http://localhost:9000` by default (`-Diwish.server.url=...` to change it).
Open **two or three client windows** and sign in as different seeded users who are friends.

Unsent messages are kept in `~/.iwish/outbox-<userId>.json`. Delete that file to start clean.

## 4. What to check

Signed in, the menu has **Messages** (direct chats) and **Secret chats**.

### Direct chat (F10)
- [ ] Friends page, chat icon on a friend's card: opens the chat with that friend, also on a double press, and the new chat shows in the list right away.
- [ ] Messages lists only your friends' direct chats; search by name or `@username` works.
- [ ] Opening a chat loads the full history, oldest first, with day dividers.
- [ ] A message from window A shows in window B within about 2 seconds.
- [ ] Your message shows **Sending…** for a moment, then becomes a normal bubble.
- [ ] Empty chat shows "Say hello to …"; no chats shows "No conversations yet".
- [ ] Long text (near 2000 characters), emoji, Arabic (RTL) text and pasted line breaks display correctly.
- [ ] A small counter under Send shows the characters used, like `350/2000`. Over 2000 the Send button is disabled and the counter turns red.
- [ ] Both friends send at the same moment, several times: both windows end with every message, in the same order.
- [ ] Text with nothing visible (only spaces or zero-width characters) cannot be sent.

### Offline and restart (F10)
- [ ] Stop the server, send two messages: both show **Sending…** and a yellow "Can't reach the server" note.
- [ ] Start the server again: both are sent **in order**, and the server has each one **once**.
- [ ] Stop the server, send a message, close the client, start the server, open the client and sign in:
      the message is sent. Open `~/.iwish/outbox-<userId>.json` while it waits: it has no token.
- [ ] Send a message offline, go to another page (e.g. Home), start the server: it is sent within about 5 seconds.

### Secret chat (F11)
- [ ] A friend's wishlist, **Secret chat** on a wish card: opens that gift's chat, also on a double press, and it shows in the list right away.
- [ ] Secret chats lists only SECRET chats, named "Gift item #<id>" (names come later with F05).
- [ ] Each friend's name shows above their bubbles; the note says the owner can't see the chat.
- [ ] The owner of the item never sees the chat (not in their list, 403 if they try to join).
- [ ] A user who is not a friend of the owner gets 403; a removed item gets 404.
- [ ] No "Sent"/"Seen" label in secret chats.

### Seen (F12)
- [ ] After you send in a direct chat, **Sent** shows under your newest message.
- [ ] When the friend opens the chat, it changes to **Seen** within one poll (about 2 seconds).
- [ ] When the friend replies, the label disappears (their message is now the newest).

### Errors and sign-out
- [ ] Remove the friendship while a chat is open: within 2 seconds the old messages turn grey but stay readable,
      a grey note says you're no longer friends, the composer is disabled, and queued messages show **Not sent**.
- [ ] Remove the friendship while that chat is not open: within about 10 seconds its row in the list turns grey
      and says "No longer friends". Opening it shows "You're no longer friends" and sending stays off.
- [ ] Leave the Messages screen and come back: the ended chat is gone from the list, because the server no longer
      lists it or returns its history (expected with the current server).
- [ ] Re-adding the friend restores the chat and its history; if the chat is still open it comes back by itself within about 10 seconds.
- [ ] Secret chat: when you stop being friends with the item's owner, the open chat turns grey and read-only the same way.
- [ ] Sign out while a chat is open: polling stops, you are back at sign-in, no error dialogs.
- [ ] Double-click to open a chat or a secret chat: only one request is sent (server log / one conversation).

### Screens
- [ ] Check at full size and at the smallest window (900 × 640): no cut text, overlaps or broken alignment.

## 5. HTTP routes the client uses

All match the server's `docs/HTTP_API.md` ("Chat and saved history").

| Route | Client caller | Expected |
| --- | --- | --- |
| `GET /api/conversations?afterId=` | `ChatApi.conversations` | 200 |
| `POST /api/conversations/direct` | `DirectChatApi.openDirect` | 201 new / 200 existing |
| `POST /api/wish-items/{id}/secret-conversation` | `SecretChatApi.joinSecret` | 201 / 200, 403, 404 |
| `GET /api/conversations/{id}/messages?afterId=` | `ChatApi.messages` | 200 |
| `POST /api/conversations/{id}/messages` | `ChatApi.send` | 201 new / 200 same retry / 409 |
| `POST /api/conversations/{id}/read` | `ChatApi.markRead` | 204 |
| `GET /api/conversations/{id}/messages/{messageId}/seen` | `SeenApi.seenStatus` | 200, 403 for non-sender |

## 6. Reporting a problem

Open a GitHub issue (or comment on the PR of that slice) with this template:

```text
Title: [F10|F11|F12] short description

Branch (server / client): feature/... / feature/...   (commit: git rev-parse --short HEAD)
Database: MySQL version, migrations applied (002, 003, 004?)
Users: which seeded users / how many client windows

Steps:
1.
2.
3.

Expected:
Actual:

Server log (the lines around the error):
Client console output:
Screenshot: (attach)
Happens every time? yes / sometimes
```

Failing automated test? Paste the test name and the `target/surefire-reports/<TestName>.txt` content.
