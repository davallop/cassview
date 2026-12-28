# Performance, recovery and privacy

[Home](../README.md) · [Settings](features.md#settings) · [Run tests](build.md)

## Performance settings

| Setting | Default | Range |
| --- | --- | --- |
| Connect timeout per attempt | 5 seconds | 1–120 seconds |
| Request timeout | 2 seconds | 1–600 seconds |
| Schema timeout | 20 seconds | 1–600 seconds |
| Rows per page | 50 | 10–500 |
| Cache per tab | 8 MiB | 1–64 MiB |

Reconnect to apply new timeouts and page size. Cassandra may return a
different number of rows than requested.

Each tab keeps up to five recent pages. Older pages are removed first.
The current page stays visible even if it exceeds the budget. The estimate includes column names and server warnings. It
excludes driver buffers, UI components and other tabs.

When a schema refresh arrives during a request, the tab waits for the operation to finish before updating the keyspace selector. If the selected keyspace disappeared, CassView clears the results and resets **Allow changes**. The editor text stays in the tab.

## Reconnect

After a temporary outage the driver can re-establish connections. For a fresh
session, select the connection in Explorer and press Ctrl+Shift+R. Wait for
ongoing work first. CassView opens the new connection and reads metadata
before replacing the old session. Tabs survive, results and write opt-ins
are reset. Check whether a timed-out write took effect before retrying.
Ctrl+L focuses Explorer search, Ctrl+E the editor and Ctrl+G the result grid.

## Recover drafts

Draft recovery defaults to off and honors the existing restore preference.
Changes schedule a snapshot on the Swing event thread within about two seconds.
A single worker replaces drafts for open profiles in a SQLite transaction.
Restoring leaves the checkpoint intact until a subsequent save. Explicit
disconnect removes that profile's drafts. Turning recovery off deletes saved
drafts after confirmation. A crash may lose changes since the last commit.
Restored text is unsaved and never runs automatically.

## Local privacy

The POSIX workspace directory uses owner-only permissions. Windows inherits the user profile ACL. Import error files store a record number and a general error, excluding raw exception messages.

The database at ~/.cassview/library.db is unencrypted. PASSWORD statements
are filtered from drafts, history and favorites. Other CQL literals, comments
and identifiers may contain confidential data. Disable recovery and history
when needed. Back up the entire .cassview directory with the app closed before
upgrading. Existing profiles and library tables retain their 0.9 formats.

## Diagnostics

**View diagnostics** shows recent error categories. Optional file logging defaults
to off. Only UTC timestamps and fixed categories go to ~/.cassview/events.log.
Rotation at 64 KiB keeps one previous file, events.previous.log. Disabling
logging leaves existing files on disk. This policy covers CassView events,
not terminal output from the JVM or dependencies.

## Verification

Run Maven tests as described in [Build and test](build.md). Set
CASSVIEW_DESKTOP_TEST=true for the Swing recovery and session replacement
checks. For local disposable labs only, enable CASSVIEW_DISPOSABLE_DB=true,
set CASSVIEW_TEST_HOST=127.0.0.1 and CASSVIEW_EXPECTED_CLUSTER to the exact
lab name. OutageTest drops its own local relay sockets and retries a read.
CASSVIEW_LOAD_TEST=true additionally creates a temporary keyspace on
127.0.0.1 port 9042 in datacenter1, inserts 10,000 rows, verifies unique
IDs across pages and drops the keyspace in a finally block.

## Dependency review

The [runtime dependency inventory](dependencies.csv) records the 45
packaged JARs, SHA-256 digests and license names from local Maven POMs
including parent declarations. Netty 4.1.142.Final, Jackson 2.18.13 and
SQLite JDBC 3.55.0.0 are included. Before publication review bundled JDK
notices, shaded and native components, multi-license choices and current
vulnerability reports. See the [dependency review](notice-review.md) and [CassView license](../LICENSE).
