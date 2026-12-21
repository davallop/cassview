# How CassView works

[Home](../README.md) · [Features](features.md) · [Build and test](build.md)

CassView is a Java 21 desktop app. It connects directly to Cassandra.
There is no CassView web server to install. Demo uses an in-memory data
source so you can explore the interface offline.

## Main components

| Layer | Technology | Responsibility |
| --- | --- | --- |
| Desktop | Swing and FlatLaf | Windows, themes, Explorer, tabs and dialogs |
| Editor | RSyntaxTextArea and AutoComplete | CQL highlighting, search and suggestions based on schema metadata |
| Database | Apache Cassandra Java Driver | Sessions, typed parameters, consistency, paging and schema metadata |
| Data tools | Commons CSV and Jackson | CSV and JSON parsing, import validation and export |
| Local storage | SQLite and Java properties | Preferences, query library, optional drafts and connection profiles |
| Credentials | Java Keyring | Optional passwords in Windows Credential Manager or a Linux desktop keyring |
| Packaging | Maven and jpackage | Build the application and bundle Java with each native installer |

## What happens when you run a query

1. **Connect.** CassView opens a driver session and reads schema metadata.
   A named connection owns the session. Several tabs can share it.
2. **Prepare.** The tab supplies its keyspace and consistency. For parameterized
   CQL, the driver provides types so CassView can bind values separately.
   Writes require confirmation.
3. **Execute.** A background worker sends the request. Swing updates the
   results on its UI thread. A stopped request can still finish on the server.
4. **Display.** The grid reads the current page directly. Next fetches more
   rows on demand. A small cache lets you revisit recent pages.
5. **Reconnect.** CassView verifies the replacement session before switching.
   It keeps editor text, clears previous results and resets **Allow changes**.

## Desktop integration

Explorer creates column nodes on expansion. Query tabs show progress while
background work runs. A manual check in **Settings → Editor** contacts
GitHub only when the build specifies a repository. It compares a numeric
release tag with the Maven version. No downloads or installations follow.

## Where data goes

| Location | Contents |
| --- | --- |
| Cassandra | Tables, rows, schema and role changes |
| `~/.cassview/profiles.properties` | Connection details and optional certificate or SSH paths |
| `~/.cassview/library.db` | Settings, account references, favorites, optional history and drafts |
| OS credential store | Passwords explicitly saved for direct connections |
| `~/.cassview/events.log` | Optional timestamps and error categories |

The local library is unencrypted. See [privacy and recovery](stability.md)
before saving sensitive CQL.

## Find the code

Start in [app.cassview](../src/main/java/app/cassview/).

- **CassView**, **Query** and **Results** manage the workspace and query lifecycle.
- **Database**, **Transport** and **Vault** handle Cassandra, TLS, SSH and credentials.
- **Catalog**, **SchemaDiff** and **Analyzer** inspect schema and CQL.
- **Rows**, **Importer** and **TestData** validate data before applying changes.
- **Library**, **Recovery**, **Diagnostics** and **Tuning** handle local state and settings.

[Runtime dependencies](dependencies-0.10.csv) · [Test sources](../src/test/java/app/cassview/) · [Verification](verification.md)
