# CassView

Created by **Daniel Valdés López** ([@davallop](https://github.com/davallop)) · [Apache 2.0](LICENSE) · [Changelog](CHANGELOG.md)

A desktop client for **Apache Cassandra 4 and 5** on **Windows and Linux**.
Explore tables, run CQL, edit rows and compare schemas across clusters.

**0.14.0 preview** · [All features](docs/features.md) · [Technical overview](docs/architecture.md) · [Test results](docs/verification.md)

| Local verification | Windows | Linux | Cassandra |
| --- | --- | --- | --- |
| [51 tests passed](docs/verification.md) | MSI · ZIP | DEB · RPM · AppImage | 4.1.12 · 5.0.9 |

![CassView with the Explorer, CQL editor and sample orders](docs/screenshots/dark.png)

[See the light theme](docs/screenshots/light.png)

## Start CassView

| Platform | Local build | How to start |
| --- | --- | --- |
| Windows | `CassView-0.14.0.msi` | Install, then open CassView from Start. |
| Windows portable | `CassView-0.14.0-windows-x64.zip` | Extract all files and launch CassView.exe. |
| Linux amd64 | `cassview_0.14.0_amd64.deb` | Open with the package installer on Ubuntu. |
| Linux RPM | `cassview-0.14.0-1.x86_64.rpm` | Install with your package manager. |
| Linux portable | `CassView-0.14.0-x86_64.AppImage` | Make executable and run. |

These unsigned packages include Java. Local builds live in `target/v0.14.0/dist/`.
[Install and upgrade](docs/installation.md) · [Troubleshooting](docs/faq.md)

For a source checkout, follow [Build and test](docs/build.md).

## Try it without a server

1. Open CassView. **Demo** shows sample orders from `store.orders`.
2. Choose **Filter**, enter `10481` for `order_id` and run the search.
3. Double-click a result cell to inspect its value.
4. Choose **Compare** in Explorer. Compare `store` with `store_preview` to see schema differences.

Demo changes disappear on exit. Demo supports the sample query and key filter.
Use a real test cluster for arbitrary CQL, authentication and schema changes.

## Connect to Cassandra

Choose **Connect**. Enter a profile name, contact points, port, local data
center, environment and credentials. Use TLS for remote connections.
Start with a read-only role. Double-click a table to read up to 100 rows.

**Before writing**, check the connection badge on the tab. Selecting a different
connection in Explorer leaves existing tabs attached to their original connection.

## Find a guide

| I want to… | Read |
| --- | --- |
| See what CassView supports | [Feature catalog](docs/features.md) |
| Connect, save accounts or recover work | [Workspace](docs/workspace.md) · [Passwords](docs/credentials.md) · [Recovery](docs/stability.md) |
| Query, inspect or change data | [Editor](docs/editor.md) · [Results and scripts](docs/productivity.md) · [Row editing](docs/database.md) |
| Load or generate rows | [Import and export](docs/import-export.md) · [Test data](docs/test-data.md) |
| Manage a cluster | [Schema designer](docs/schema.md) · [Administration, roles, TLS and SSH](docs/administration.md) |
| Compare environments or analyze queries | [Developer tools](docs/developer-tools.md) |
| Understand or verify the code | [Architecture](docs/architecture.md) · [Build and test](docs/build.md) · [Verification](docs/verification.md) |

## Project status

This is a pre-release build. [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
