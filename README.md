# I Wish Java Project ITI

Initial Java project skeleton for Youssef, Rokaya, Ramez, and Soliman.

The starter is configured for a JavaFX desktop client (FXML + CSS), local HTTP communication, and a server-side MySQL JDBC dependency. The client can check a running server immediately. Project features and the final design system remain for the team.

## Requirements

- JDK 21 or newer (build checked locally with JDK 25).
- MySQL 8.x for database development.
- NetBeans for project development, or a terminal.
- Internet access for the first Maven Wrapper build to download Maven/dependencies.

## Structure

```text
client/       JavaFX client, FXML/CSS, and asynchronous HTTP connection check
server/       Local HTTP server and /api/health endpoint
database/     Initial MySQL creation script; domain tables still to be agreed
config/       Example server database configuration; no credentials included
pom.xml       Parent Maven project
mvnw          Maven Wrapper for Linux/macOS
mvnw.cmd      Maven Wrapper for Windows
```

## Run immediately

No manual JavaFX SDK download, module-path editing, or web-server installation is needed. Maven downloads the JavaFX libraries for your operating system. Use the existing JDK 21+.

Open two terminals at the repository root.

**Terminal 1 - HTTP server**

```bash
./mvnw -pl server compile exec:java
```

**Terminal 2 - JavaFX client**

```bash
./mvnw -pl client javafx:run
```

On Windows replace `./mvnw` with `mvnw.cmd`. In NetBeans, open the parent Maven project and its modules; run the same Maven goals for the respective module.

The server starts at `http://localhost:9000`. The client automatically checks `GET /api/health` and displays **Connected to the i-Wish HTTP server.** Use **Check connection** to retry. Starting the client first is supported; it shows a useful offline message.

## Build JARs and run checks

```bash
./mvnw clean verify
java -jar server/target/iwish-server-0.1.0-SNAPSHOT.jar
```

Then in another terminal:

```bash
java -jar client/target/iwish-client-0.1.0-SNAPSHOT.jar
```

Keep each module's `target/lib/` beside its JAR when copying it. Build on the target operating system so the JavaFX native libraries match. Maven launch commands are the simplest development workflow.

Automated server checks cover health responses, missing routes, unsupported methods, and concurrent clients. To run the optional JavaFX window/online/offline/invalid-address smoke check on a desktop with a display:

```bash
./mvnw -pl client -Diwish.uiTest=true test
```

## Local network use

Defaults work without configuration on one machine. For other clients on your trusted local network, start the server with:

```bash
./mvnw -pl server -Diwish.http.host=0.0.0.0 compile exec:java
```

Enter `http://SERVER_LAN_IP:9000` in each client's **Server address** field. Allow the chosen server port through the host firewall if needed.

| Setting | Default | Override |
| --- | --- | --- |
| Server bind address | 127.0.0.1 | `-Diwish.http.host=...` or `IWISH_HTTP_HOST` |
| Server port | 9000 | `-Diwish.http.port=...` or `IWISH_HTTP_PORT` |
| Client server URL | http://localhost:9000 | UI field, `IWISH_SERVER_URL`, or JVM property `iwish.server.url` |

If port 9000 is occupied, select another server port and update the client URL.

## Where to contribute

- Entry points: `ClientApplication.java`, `ClientLauncher.java`, `ServerApplication.java`.
- Initial screen: `client/src/main/resources/iti/iwish/client/starter.fxml`.
- Initial stylesheet: `starter.css` beside the FXML. This is a neutral starter layout; the team will agree the design system separately.
- Asynchronous HTTP client and connection-check behavior: `StarterController.java`.
- HTTP routing and JSON responses: `ServerApplication.java`.
- Add feature screens/controllers and HTTP handlers according to assigned Trello tasks.
- Work in a feature branch, build/check it, and request teammate review.

Implemented HTTP contract:

```text
GET /api/health
200 Content-Type: application/json; charset=utf-8
{"status":"ok"}

Unknown route: 404 {"error":"Not found"}
Unsupported method on /api/health: 405, Allow: GET
```

## MySQL and scope

MySQL Connector/J remains configured on the server. The connection-check starter does not require database credentials. Domain tables, database operations, authentication, and other project features remain for the team.

`database/schema.sql` creates only the initial `iwish` database when explicitly run by an authorized MySQL user. `config/database.env.example` documents planned settings; it is not loaded yet. Keep real credentials in ignored local configuration, never in client code or Git.

Technical choices: Java 21+; JavaFX 21.0.9 controls/FXML/media; local HTTP using JDK HttpServer/HttpClient; Maven Wrapper; server-side MySQL JDBC.

References: [JavaFX setup](https://openjfx.io/openjfx-docs/), [JDK HTTP server](https://docs.oracle.com/en/java/javase/21/docs/api/jdk.httpserver/com/sun/net/httpserver/HttpServer.html).
