# I Wish Java Client ITI

JavaFX desktop client for Youssef, Rokaya, Ramez, and Soliman. This is the renamed original repository; its complete history is retained. The HTTP server and MySQL files now live in [https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI).

## Run

Use JDK 21+ and run from this repository root:

```bash
./mvnw javafx:run
```

On Windows use `mvnw.cmd javafx:run`. Maven downloads the JavaFX dependencies; no manual JavaFX SDK setup or sibling checkout is required. In NetBeans open this root Maven project.

Start the server separately. The starter checks `http://localhost:9000/api/health` automatically. Enter a different server URL in the window for local-network testing. An offline server produces a useful message and can be retried. `IWISH_SERVER_URL` or JVM property `iwish.server.url` sets the initial address.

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

- Work on the assigned Trello feature in a branch and request a teammate review.
- Keep SQL, database credentials, and MySQL dependencies in the server repository.
- Agree API changes in the [authoritative HTTP contract](https://github.com/Yusef-Adel/I-Wish-Java-Server-ITI/blob/main/docs/HTTP_API.md) before changing client/server behavior.
- Keep UI work asynchronous for network operations. Global CSS is shared; the final product design system remains to be agreed.

Repository split from the original combined starter on 7 December 2026. The server starts with a source-linked extraction commit. Domain features remain for the team.
