# CQL editor

[Home](../README.md) · [Results and scripts](productivity.md) · [Analyze CQL](developer-tools.md)

## Run a query

1. Select the connection in Explorer. Open **New query** or double-click a table.
2. Choose a keyspace and consistency. Use qualified table names if the server does not support a per-request keyspace. CassView rejects `USE`.
3. Type CQL. Use **Format**, **Find** or **Analyze** before running.
4. Select part of the text to run only that part. With no selection, **Run** uses the entire editor.
5. Review the result, elapsed time and warnings. Multiple statements open [script review](productivity.md).

Use **Allow changes** for non-SELECT statements. Check the tab badge before confirming.
For DELETE, DROP and TRUNCATE, type `DELETE` to confirm. This also applies to scripts and pending row deletions. Production connections require the connection name as well.
Server warnings are hidden for statements containing the PASSWORD keyword.
A query with `ALLOW FILTERING` can scan many partitions.

## Keyboard shortcuts

| Keys | Action |
| --- | --- |
| Ctrl+T / Ctrl+W | New tab / close tab |
| Ctrl+O / Ctrl+S | Open / save a CQL file |
| Ctrl+F | Find or replace |
| Ctrl+Space | Suggest keywords, tables and columns |
| Ctrl+Enter | Run selection or editor |
| Ctrl+L / Ctrl+E / Ctrl+G | Focus Explorer search / editor / results |
| Ctrl+Shift+R | Reconnect the selected Explorer connection |
| Enter on a result cell | Inspect the value |

Suggestions use cached metadata. Quote case-sensitive names manually.

## Reuse a query

- **Favorite** saves text with a name, description and folder. Filter entries in **Favorites**.
- **History** records single statements, profile, keyspace, timestamp, outcome and first-page details when enabled. The default retention is 30 days.
- Opening a saved entry creates a tab. You choose when to run it.
- Turning history off stops new entries. Use **Delete all existing history** to erase old ones.

History, favorites and drafts use an unencrypted [local library](stability.md).
CassView excludes statements with a PASSWORD keyword. Other sensitive values
can still appear in literals and comments. Saving a PASSWORD statement to a
plain file requires confirmation.

## Revisit results

**Previous** and **Next** navigate recent pages. A cached page may be stale.
Run the query again for current data. Changing the text, keyspace or consistency
clears the cache. [Export CSV](import-export.md) saves one page.
