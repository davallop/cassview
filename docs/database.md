# Edit rows

[Home](../README.md) · [Import](import-export.md) · [Generate data](test-data.md)

1. Double-click the table in Explorer. Keep the generated SELECT unchanged.
2. Select a row and choose **Table tools → Edit rows**.
3. Stage inserts, edits or deletes. Undo the last action or cancel all pending changes.
4. Review the statements and bound values. Confirm the destination.
5. Check applied, skipped and failed counts. Results reload from the first page.

| Operation | Behavior |
| --- | --- |
| Insert | IF NOT EXISTS skips existing keys. |
| Edit | Keys are fixed. UPDATE can recreate a row deleted by another client. |
| Delete | Requires every primary key component. |
| Values | Enter raw text for text columns and CQL literals for other types. An empty string differs from NULL. |
| TTL | Applies to written values on a live cluster. Demo ignores TTL. |

Each statement runs independently. Use CQL for counter tables and tables
with static columns. Reopen the table after a schema change.
