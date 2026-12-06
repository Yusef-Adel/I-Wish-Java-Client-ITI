# I Wish Java Project ITI

Initial Java project skeleton for Youssef, Rokaya, Ramez, and Soliman.

This repository contains separate client/server entry points and a MySQL JDBC dependency on the server. The entry points currently print starter messages and exit. Networking, GUI, authentication, database connections, and other project features are for the team to implement.

## Requirements

- JDK 21 or newer (build checked locally with JDK 25).
- MySQL 8.x for database development.
- NetBeans for project development, or a terminal.
- Internet access for the first Maven Wrapper build to download Maven/dependencies.

## Structure

```text
client/       Client Maven module and ClientApplication entry point
server/       Server Maven module and ServerApplication entry point
database/     Initial MySQL creation script; domain tables still to be agreed
config/       Example server database configuration; no credentials included
pom.xml       Parent Maven project
mvnw          Maven Wrapper for Linux/macOS
mvnw.cmd      Maven Wrapper for Windows
```

## Build and run

From the repository root on Linux/macOS:

```bash
./mvnw clean package
java -jar client/target/iwish-client-0.1.0-SNAPSHOT.jar
java -jar server/target/iwish-server-0.1.0-SNAPSHOT.jar
```

On Windows use `mvnw.cmd clean package`, then the same `java -jar` commands.

Keep `server/target/lib/` beside the server JAR when copying it; this contains the MySQL driver and its runtime dependencies. Both entry points currently print a message and exit; they do not connect to each other or MySQL yet.

In NetBeans, choose **File > Open Project**, select the repository root, and open its client/server modules. Use the configured JDK 21+ and build the parent project. Each module has its own main class.

## MySQL starting point

Using an account permitted to create databases:

```bash
mysql -u YOUR_ADMIN_USER -p < database/schema.sql
```

The script creates only the `iwish` database if absent; it does not create accounts or domain tables. Agree the schema as a team before adding tables. Do not run it against another project's database.

Copy `config/database.env.example` to `config/database.env` and fill in local credentials when implementing the server connection. The example is a reference only; there is no configuration loader yet. Use a dedicated application database user with the necessary permissions, and keep credentials out of Git. Only the server should connect to MySQL.

## Start contributing

1. Agree the UI baseline, MySQL schema, and client-server communication format.
2. Create a branch for your Trello task, for example `feature/f01-registration`.
3. Implement your feature's client, server, and database work as applicable.
4. Build locally, push your branch, and open a pull request for teammate review.
5. Link the pull request and checks to the Trello card.

Repository visibility is private. The owner will need teammates' GitHub usernames to invite them.

## Documentation

- [Apache Maven Wrapper](https://maven.apache.org/tools/wrapper/)
- [MySQL Connector/J](https://dev.mysql.com/doc/connector-j/en/)

No project features or final GUI/database design are implemented in this initial commit.
