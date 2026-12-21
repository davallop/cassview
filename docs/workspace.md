# Workspace and connections

[Home](../README.md) · [Accounts](credentials.md) · [TLS and SSH](administration.md)

## Open a session

1. Choose **Connect**. Load a profile or enter a unique name, hosts, port and local data center.
2. Choose Development, Testing, Staging or Production. Legacy profiles without an environment default to Production.
3. Enter credentials. Use TLS for remote hosts. Open **Advanced** for custom certificates or SSH.
4. Enable **Save profile settings** to remember connection details. Password storage is a [separate choice](credentials.md).

## Work across connections

- **Explorer** chooses the connection for new tabs and administration tools.
- **An existing tab** keeps its own connection. Check its badge before every write.
- **Ctrl+L** filters the tree by keyspace, table or qualified name. Clear the filter to restore expanded branches.
- **Enter** or a double-click opens the selected table. Use **Refresh schema** after external changes. Reopen a table whose definition changed.
- **Ctrl+Shift+R** reconnects while preserving text. It clears results and resets write approval.

Production changes require typing the connection name. Cassandra roles determine
actual access. Use separate profile names for simultaneous accounts.

## Keep your work

Use **Save CQL** for a durable file. Optional [draft recovery](stability.md)
reopens text when the same profile reconnects. Closing tabs or disconnecting
discards their recoverable drafts. Disconnect checks all affected tabs first.

In **Settings → Editor**, choose light, dark or system colors and adjust
font and size. System mode reads the platform background when the app
starts or settings are applied.
