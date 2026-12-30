# CassView

Created by **Daniel Valdés López** ([@davallop](https://github.com/davallop)) · [Apache 2.0](LICENSE) · [Changelog](CHANGELOG.md)

A desktop client for **Apache Cassandra 4 and 5** on **Windows and Linux**.
Explore tables, run CQL, edit rows and compare schemas across clusters.

[**Download CassView**](#start-cassview) · [All features](docs/features.md) · [Technical overview](docs/architecture.md)

![CassView with the Explorer, CQL editor and sample orders](docs/screenshots/dark.png)

[See the light theme](docs/screenshots/light.png)

## Start CassView

Choose your platform below. Each package includes Java and connects to an
existing Cassandra cluster. You can also explore the built-in demo offline.

| Platform | Download | How to start |
| --- | --- | --- |
| Windows x64 | [**Download MSI**](https://github.com/davallop/cassview/releases/download/v1.0.0/CassView-1.0.0.msi) | Run the installer, then open CassView from Start. |
| Windows x64 · Portable | [**Download ZIP**](https://github.com/davallop/cassview/releases/download/v1.0.0/CassView-1.0.0-windows-x64.zip) | Extract the entire ZIP and run `CassView.exe`. |
| Ubuntu / Debian · amd64 | [**Download DEB**](https://github.com/davallop/cassview/releases/download/v1.0.0/cassview_1.0.0_amd64.deb) | From the download folder, run `sudo apt install ./cassview_1.0.0_amd64.deb` to install dependencies. |
| Fedora / RHEL · x86_64 | [**Download RPM**](https://github.com/davallop/cassview/releases/download/v1.0.0/cassview-1.0.0-1.x86_64.rpm) | Install the file with your package manager. |
| Linux x86_64 · Portable | [**Download AppImage**](https://github.com/davallop/cassview/releases/download/v1.0.0/CassView-1.0.0-x86_64.AppImage) | Make the file executable, then run it. |

Packages are unsigned. [Checksums and all downloads](https://github.com/davallop/cassview/releases/tag/v1.0.0)

[Install and upgrade](docs/installation.md) · [Troubleshooting](docs/faq.md)

Prefer to build from source? Follow the [build guide](docs/build.md).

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

If you need a jump host, enable TLS and open **Connect → Advanced → SSH**.
See [certificates and SSH tunnels](docs/administration.md#tls-and-ssh).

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
| Understand or build the code | [Architecture](docs/architecture.md) · [Build guide](docs/build.md) |

## Project resources

[Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
