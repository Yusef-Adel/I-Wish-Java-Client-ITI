# I Wish Java Client ITI

JavaFX desktop client for Youssef, Rokaya, Ramez, and Soliman. This is the renamed original repository; its complete history is retained. The HTTP server and MySQL files now live in [https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI).

## App walkthrough

i-Wish has two independent repositories: this JavaFX desktop client and the [HTTP server](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI), which owns MySQL access and credentials. Start the server first; the client connects to `http://localhost:9000` by default.

Register and sign in, connect with friends, build a wishlist from the catalog, and contribute to friends' wishes. Notifications reveal completed gifts and any available private greeting video. The app also supports direct friend chats and secret chats tied to a wish item. See the server README and [HTTP contract](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI/blob/main/docs/HTTP_API.md) for database setup and API behavior.

## Run

Use JDK 21+ and run from this repository root:

```bash
./mvnw javafx:run
```

On Windows use `mvnw.cmd javafx:run`. Maven downloads the JavaFX dependencies; no manual JavaFX SDK setup or sibling checkout is required. In NetBeans open this root Maven project.

Start the server separately with MySQL configured for accounts. The default screen provides username sign-in and registration, with an editable server address. Signed-in users enter the shared shell and notifications/gift screens. Offline requests show retryable feedback. `IWISH_SERVER_URL` or JVM property `iwish.server.url` sets the initial address.

## Build and verify

```bash
./mvnw clean verify
java -jar target/iwish-client-0.1.0-SNAPSHOT.jar
```

Keep `target/lib/` beside the JAR. Build on the target OS so the JavaFX native libraries match. Normal checks do not need a desktop. For the optional JavaFX UI check on a machine with a display:

```bash
./mvnw -Diwish.uiTest=true test
```

## Feature structure

```text
src/main/java/iti/iwish/client/
  ClientApplication.java
  ClientLauncher.java
  common/http/ApiClient.java
  features/connection/
    ConnectionController.java
    ConnectionApi.java
    ConnectionStatus.java
src/main/resources/iti/iwish/client/
  common/styles/app.css
  features/connection/
    connection.fxml
    connection.css
```

The connection feature is the working example of the agreed organization. JavaFX controllers handle screen actions; API classes call HTTP; models hold feature data. Classes sit directly in each feature folder. Maven resources mirror feature names for FXML and optional CSS. The application owns the shared HTTP client and supplies feature dependencies when loading FXML.

For a new Friends feature, follow `features/friends/FriendsController.java`, `FriendsApi.java`, and `Friend.java`, with `friends.fxml` and optional `friends.css` in the matching resources folder. These are conventions, not implemented friend features. See [feature guide](docs/FEATURE_STRUCTURE.md).

## Team workflow

- Start from latest **Dev**, work in `feature/<feature-name>`, verify changes, and open PRs targeting **Dev**. Promotion to main is separate.
- Keep SQL, database credentials, and MySQL dependencies in the server repository.
- Agree API changes in the [authoritative HTTP contract](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI/blob/Dev/docs/HTTP_API.md) before changing client/server behavior.
- Keep UI work asynchronous for network operations. Use the [shared JavaFX UI baseline](docs/UI_DESIGN_SYSTEM.md), bundled fonts and component preview; full domain screens remain feature work.

Repository split from the original combined starter on 7 December 2026. The server starts with a source-linked extraction commit. Remaining domain features stay assigned to their owners.

## Shared HTTP foundation (F13)

`ApiClient.get` preserves the connection starter. `ApiClient.request(serverUrl, path, method, json, bearerToken, idempotencyKey)` sends async UTF-8 JSON and explicit session/retry headers, returning the HTTP status/body to the feature API. Requests are restricted to server-relative `/api/` paths; redirects are not followed. Never put a token in a URL. Keep F01's token in memory tied to its exact server origin and clear it on origin change/logout/401. The transport does not authorize users; AccountsApi and ClientSession now supply the account/session boundary.

`ConnectionApi.checkDatabase(serverUrl)` calls `/api/ready` to check HTTP→MySQL schema connectivity; the current screen continues using `/api/health` so it works without database configuration. To test against a separately running configured server:

```bash
./mvnw -Diwish.liveServer=http://localhost:9000 test
```

The optional live test uses this repository's real ApiClient and ConnectionApi, and requires both health and readiness. Normal tests use an isolated local HTTP fixture. No SQL/MySQL dependency or credentials are needed in this repository.

Shared UI resources: client common/styles/AppTheme.java, common/styles/app.css and component-gallery.fxml. See the client UI_DESIGN_SYSTEM.md before styling feature screens.

## F01/F09 feature integration

Reuse the application-owned `ClientSession`, `AccountsApi`, `ApiClient` and shared `AppShellController`; see the [matching server integration guide](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI/blob/main/docs/F01_F09_INTEGRATION.md). Controllers own screen lifecycle and implement `close()` when they have asynchronous work or media. ClientApplication closes the previous screen on navigation/logout/401. Tokens are memory-only and tied to the server origin.

For the original database-independent connection screen: `./mvnw -Diwish.connectionOnly=true javafx:run`. It still uses `/api/health`; registration/login need MySQL. The signed-in inbox may be empty until F08 creates real completions and notifications. No fake funding endpoints or gift data are installed on startup.

Run each opt-in GUI suite in a separate Maven invocation on a desktop:

```bash
./mvnw -Dtest=ConnectionUiSmokeTest -Diwish.uiTest=true test
./mvnw -Dtest=AccountsUiSmokeTest -Diwish.accountsUiTest=true test
./mvnw -Dtest=GiftsUiSmokeTest -Diwish.giftsUiTest=true test
./mvnw "-Dtest=ChatUiSmokeTest,SecretChatUiSmokeTest" -Diwish.chatUiTest=true test
```

After registration, the first sign-in on that screen shows the first-wish empty state. The Notifications action opens the inbox. The recipient can play the bundled two-second greeting as soon as an authorized completed gift loads. JavaFX Media plays a temporary copy and releases it on navigation or sign-out. Playback requires compatible platform media codecs.

### Linux video playback (Ubuntu 26.04+ / FFmpeg 8)

JavaFX `21.0.9` (`javafx-media-21.0.9-linux.jar`) bundles `libavplugin-ffmpeg-56` through `libavplugin-ffmpeg-60`. Newer Linux releases such as Ubuntu 26.04 ship FFmpeg 8 (`libavformat.so.62` / `libavcodec.so.62`), which causes `MediaPlayer` to show *"This computer cannot play the greeting. Check its JavaFX media codecs, then try again."*

To play gift videos inside the app on Ubuntu 26.04+ without changing system packages:

```bash
./scripts/run-linux-ffmpeg60.sh -Diwish.server.url=http://127.0.0.1:9000
```

The script checks whether `libavformat.so.60` is available on the host. If not, it creates an isolated symlink directory at `~/.local/lib/iwish-ffmpeg60` pointing to only the FFmpeg 6.x (`.so.60`) libraries and their direct dependencies inside the `gnome-46-2404` and `mesa-2404` snaps, then launches `./mvnw javafx:run` with `LD_LIBRARY_PATH` set to that directory.
