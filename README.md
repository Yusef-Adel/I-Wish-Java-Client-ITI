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
