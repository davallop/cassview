# Administration

[Home](../README.md) · [Schema designer](schema.md) · [Compare schemas](developer-tools.md)

## Browse definitions

Right-click a keyspace or a table in Explorer. **View schema** reads a
snapshot of driver metadata on a background worker. Use Refresh schema
after external changes. Search by object kind or name and use **Related**
to navigate between a table and its indexes or views, or a type and the
columns or fields that use it. Function and aggregate signatures distinguish
overloads. Aggregates link to their state and final functions when present.
Use Ctrl+F to search, then **Copy CQL** to copy a complete definition.
Definitions are read-only. Only objects exposed by the
driver and current account are visible.

## Alter schema objects

The keyspace menu replaces replication with NetworkTopologyStrategy and
the complete list of DCs supplied. Review every DC and durable writes.
Coordinate any required repairs separately.

The table menu adds scalar columns, drops non-key columns and sets TTL or GC grace in seconds.
Create an index on a single column or a materialized view with one regular
partition column and the original primary key. Server restrictions apply.

The type editor takes one scalar field per row and can append a field.
Select an object in View schema to drop a type, index, view or table.
Demo sends generated statements to the editor for inspection only.

### Before applying changes

Review the generated CQL and environment before applying. DROP and TRUNCATE
also require typing DELETE. Production additionally requires the connection
name. There is no rollback. A failed refresh or timeout can follow a
successful change. Inspect current metadata before retrying.

[Schema browser preview](screenshots/schema.png)

## Users and permissions

**Roles** uses the connection selected in Explorer. List roles or inspect
permissions for a user. Create a role with login disabled, set its password
and enable login separately.

Membership changes grant or revoke another
role to or from the target. Permission changes operate on a named keyspace
or table. Choose the scope explicitly, including after switching keyspaces.
Check the scope in the CQL preview before applying. Cassandra
enforces authorization. The panel does not grant superuser status.

### Password changes

The password action sends a statement directly to the connected server.
The editor and confirmation show a placeholder. Use TLS and consider server
logging policy. Changing a server password does not update the local vault.

[Grant permission dialog](screenshots/grant.png)

## TLS and SSH

TLS encrypts the connection to Cassandra and verifies the server's identity.
Enable it for remote connections. If the node is reachable only through a
jump host, keep TLS enabled and configure SSH in **Connect → Advanced**.
SSH carries the connection to the jump host. TLS protects it all the way
to Cassandra.

Changing advanced settings clears **Save profile settings**. Check it again to keep
the host, port, SSH username and file paths after a successful connection.
Those fields are stored in the user's profiles.properties. Key contents
and passwords are excluded. Advanced profiles require **Enter once** and
cannot reuse direct-connection vault entries. Reopening a saved client
identity prompts for its password. Existing direct profiles still load.

### TLS certificates

A PEM bundle or DER certificate
replaces JVM trust anchors for this session. A PKCS#12 identity must include
a private key and certificate chain using the same store and key password.
Leave CA blank for default trust. Hostname checks remain enabled.

### SSH forwarding

SSH uses the system OpenSSH client on Windows or /usr/bin/ssh on Linux.
Use the standard known_hosts file or select a specific trusted file
under SSH. Selecting a file overrides the default host databases for
this connection. Use an agent or
noninteractive identity. No interactive password or host acceptance
prompt is available. The client skips SSH configuration files. Enter one
Cassandra DNS name or IPv4 address as seen by the jump host. The server
certificate must match that address. The local forward listens on IPv4
loopback on a temporary port. The driver filters peers and the TLS engine
rejects other endpoints. There is no multi-node failover through SSH.
Disconnect closes the SSH process. Reconnect if the tunnel exits.

[Advanced connection settings](screenshots/transport.png)

## Verification

CatalogTest includes offline checks for the Swing browser, identifier handling
and destructive changes. Enable disposable tests as in [Build and test](build.md).
Set CASSVIEW_TEST_VIEWS=true only on a test node with materialized views
enabled. The test creates a random keyspace, a UDT inside a map, a quoted
table, an index and optionally a view. Cleanup drops the test keyspace.
On an isolated node with Java functions enabled, CASSVIEW_TEST_ROUTINES=true
adds an integer addition function and aggregate and checks their definitions
and dependency in the catalog.

For the isolated TransportTest use the [TLS setup](build.md).
CASSVIEW_TEST_CLIENT and CASSVIEW_TEST_CLIENT_PASSWORD exercise loading
the PKCS#12 identity. CASSVIEW_TEST_ROLES=true additionally creates a
temporary keyspace and two disposable roles, changes login and grants,
then removes them. Use only a disposable lab with CassandraAuthorizer.
Set CASSVIEW_TEST_MTLS=true when client authentication is mandatory.
The test checks that a connection without the identity fails.
CASSVIEW_TEST_SSH=true uses a local OpenSSH test server on port 22288,
user lab, forwarding restricted to 127.0.0.1:9042. Provide file paths in
CASSVIEW_TEST_SSH_KEY and CASSVIEW_TEST_KNOWN_HOSTS.
