# Install CassView

[README](../README.md) · [Build from source](build.md) · [Troubleshooting](faq.md)

Use the package for your operating system and CPU. The packages include Java.
Close CassView and back up your `.cassview` folder before upgrading.
Keep that backup private. OS vault entries are stored separately.

The Windows 1.0.0 MSI and ZIP include Eclipse Temurin 25.0.5.1+2.
The MSI stops if it detects a newer installed version. Linux packages
include OpenJDK 21. On a minimal Linux system, use the native package
manager to install desktop dependencies such as HarfBuzz.

| System | Installation | Removal |
| --- | --- | --- |
| Windows x64 | Run the MSI for the current user. Open CassView from Start. | Settings → Apps → Installed apps |
| Windows portable | Extract the entire ZIP and run `CassView/CassView.exe`. | Delete the extracted application folder after closing it. |
| Ubuntu amd64 | Run `sudo apt install ./cassview_1.0.0_amd64.deb`. | `sudo apt remove cassview` |
| RPM x86_64 | From the package folder use `sudo dnf install ./cassview-1.0.0-1.x86_64.rpm` with the actual filename. | `sudo dnf remove cassview` |
| Linux AppImage | Run `chmod +x CassView-1.0.0-x86_64.AppImage`, then launch that file. | Delete the AppImage after closing it. |

**Portable** refers to the application files. The app still saves preferences
under the current user's home directory. Uninstalling leaves those files intact.
Forget stored accounts inside CassView before removing that folder.

## Orca on Ubuntu 24.04

If Orca cannot read the editor, check that `libatk-wrapper-java-jni` is installed
and Orca is running. For the amd64 DEB, start CassView with the Java accessibility
bridge enabled for this session only.

```bash
GTK_MODULES=gail:atk-bridge NO_AT_BRIDGE=0 \
JAVA_TOOL_OPTIONS="-Djavax.accessibility.assistive_technologies=org.GNOME.Accessibility.AtkWrapper \
-Xbootclasspath/a:/usr/share/java/java-atk-wrapper.jar \
-Dsun.boot.library.path=/opt/cassview/lib/runtime/lib:/usr/lib/x86_64-linux-gnu/jni \
-Djava.library.path=/usr/lib/x86_64-linux-gnu/jni" /opt/cassview/bin/CassView
```

Press Ctrl+E for the editor, Ctrl+L for the schema filter and Ctrl+G for results.

## Check the download

Compare the SHA-256 digest with a trusted copy of the matching checksum file.
From the download folder, run `Get-FileHash .\CassView-1.0.0.msi` in
PowerShell or `sha256sum --ignore-missing -c SHA256SUMS-linux` on Linux.
Preview packages are unsigned. See [verified configurations](verification.md).

## First connection

Open **Connect**, set the local data center, contact points and environment.
Verify TLS and select a read-only role. Double-click a table to read a bounded
sample. [Workspace guide](workspace.md) · [Try Demo](../README.md)
