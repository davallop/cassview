# Security

## Report privately

Use **Security → Report a vulnerability** on the official GitHub repository
once private reporting is enabled. Before that channel is available, contact
**Daniel Valdés López (davallop)** privately and request a secure channel.
Do not open a public issue or attach real data.

Include the CassView version, platform, Cassandra version, expected behavior,
impact and minimal reproduction with dummy data. Never include a password,
key, personal data or a real cluster address.

## Protect your workspace

- Start with a read-only role. Set the correct environment and verify the tab badge.
- Use TLS, verify SSH host keys and restrict database permissions on the server.
- Treat SQL and CQL files, history, favorites, drafts and exports as sensitive.
  The local SQLite database is unencrypted. PASSWORD detection is a limited safeguard.
- Use a private OS account. On Windows check the ACL inherited by
  `%USERPROFILE%\.cassview`. On Linux the application restricts the workspace
  directory to the owner on POSIX file systems.
- Treat preview packages as unsigned. Verify checksums against a trusted copy.

[Credential storage](docs/credentials.md) · [Diagnostics](docs/stability.md)
