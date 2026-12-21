# Troubleshooting

[Home](../README.md) · [Connection setup](workspace.md) · [Privacy](stability.md)

| Symptom | What to check |
| --- | --- |
| Cannot connect | Verify host, CQL port, local data center, user, TLS and firewall. SSH accepts one destination and requires a trusted host key. |
| TLS fails | Check certificate expiration, issuer, hostname and client key password. A custom CA replaces the default trust list for this session. |
| No tables appear | Clear Explorer search, refresh schema and check the role's permissions. |
| Edit rows is disabled | Open the table from Explorer and keep the generated SELECT unchanged. |
| A write timed out | Verify the actual row or schema before retrying. Stopping a client wait cannot undo a submitted operation. |
| The CSV includes hidden rows | Export saves the original current page. For selected rows and visible fields use Copy. |
| Password cannot be saved | Unlock the OS keyring or use Enter once. Advanced profiles require manual entry. |
| Missing drafts | Recovery must be enabled before editing. Reconnect under the same profile name. Closed tabs and PASSWORD statements are excluded. |
| AppImage cannot mount | Try `./CassView-0.14.0-x86_64.AppImage --appimage-extract-and-run` or install the DEB. |
| Update check unavailable | A build must identify a public GitHub repository with a published stable release. No check runs at startup. |

Use **Settings → Data and privacy → View diagnostics** for recent error
categories. Remove private data before sharing a report. See [Security](../SECURITY.md).
