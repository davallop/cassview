# Dependency notice review

[Home](../README.md) · [Third-party notices](../THIRD_PARTY_NOTICES.md) · [Hashes](dependencies.csv)

CassView 1.0.0 bundles 45 runtime JARs. Fourteen contain notice files.
For the other 31 and the additional libffi notice for JNA, the
[library map](../packaging/notices/libraries.tsv) points to 20 upstream
folders with 66 files. The [source index](../packaging/notices/sources.tsv)
lists each SHA-256, relative path and source URL.

## Updating a library

1. Compare the JAR hash and its declared license with the Maven POM, including parent POMs. Update [the inventory](dependencies.csv).
2. Inspect the JAR and source archive. When notices are missing, use the matching release tag or the license header from the exact source archive. Keep the upstream wording and referenced notice files.
3. Update both TSV files. Use forward slashes and lowercase SHA-256 hex. Keep the library map keyed by the full JAR filename, including its version.
4. Build the image and run the [packaging checks](build.md). The build fails for missing mappings, changed files and obsolete library versions. It does not fetch files during packaging.

## Scope of review

The supplemental files come from versioned repositories, except for ASM
and Java Keyring, whose notices come from the corresponding Maven source
headers. Apache driver and Netty notices include references to optional
components. Use the runtime inventory to identify the actual JARs.

## Native and shaded components

| Component | Check |
| --- | --- |
| FlatLaf, SQLite JDBC, jkeychain | The original archives retain their native payloads. The packaging check compares embedded notices with the extracted files. |
| JNA and jffi | Both ship native binaries. Each uses a different libffi snapshot. Keep the two upstream licenses separate. |
| Shaded Guava and Netty | Keep the Apache driver's binary notices and Netty's referenced license files alongside the JARs. |
| AppImage | The runtime digest in `linux.sh` matches [this revision](https://github.com/AppImage/type2-runtime/tree/fedfad51acc2860b2916a1eef32ba4a500ff31ef). The script checks the [runtime license](../packaging/appimage/LICENSE) before assembling the image. Review both when changing the runtime. |
| Java | The published Windows builds use [Eclipse Temurin 25.0.5.1+2](https://github.com/adoptium/temurin25-binaries/releases/tag/jdk-25.0.5.1%2B2). Linux builds use Ubuntu OpenJDK 21. Verify the bundled runtime's `legal/java.base/LICENSE` and the notices for each module before distribution. |

These are file and provenance checks. They do not establish license compatibility or cover every nested native dependency.

## Inventory

These links point to Maven Central artifact directories for the exact versions.
Inspect the POM, source distribution and upstream notices before publication.
The extraction result is a packaging check, not a license compatibility determination.
Review shaded Java code, native binaries and bundled Java runtimes separately.

| Artifact and upstream files | Declared terms | Notice source |
| --- | --- | --- |
| [asm-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.2/) | BSD-3-Clause | Bundled upstream |
| [asm-analysis-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-analysis/9.2/) | BSD-3-Clause | Bundled upstream |
| [asm-commons-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.2/) | BSD-3-Clause | Bundled upstream |
| [asm-tree-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-tree/9.2/) | BSD-3-Clause | Bundled upstream |
| [asm-util-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.2/) | BSD-3-Clause | Bundled upstream |
| [autocomplete-3.3.2.jar](https://repo.maven.apache.org/maven2/com/fifesoft/autocomplete/3.3.2/) | BSD-3-Clause | Bundled upstream |
| [commons-codec-1.18.0.jar](https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.18.0/) | Apache-2.0 | Embedded files |
| [commons-csv-1.14.0.jar](https://repo.maven.apache.org/maven2/org/apache/commons/commons-csv/1.14.0/) | Apache-2.0 | Embedded files |
| [commons-io-2.18.0.jar](https://repo.maven.apache.org/maven2/commons-io/commons-io/2.18.0/) | Apache-2.0 | Embedded files |
| [config-1.4.1.jar](https://repo.maven.apache.org/maven2/com/typesafe/config/1.4.1/) | Apache-2.0 | Bundled upstream |
| [dbus-java-core-4.2.1.jar](https://repo.maven.apache.org/maven2/com/github/hypfvieh/dbus-java-core/4.2.1/) | MIT License | Bundled upstream |
| [dbus-java-transport-native-unixsocket-4.2.1.jar](https://repo.maven.apache.org/maven2/com/github/hypfvieh/dbus-java-transport-native-unixsocket/4.2.1/) | MIT License | Bundled upstream |
| [flatlaf-3.8.jar](https://repo.maven.apache.org/maven2/com/formdev/flatlaf/3.8/) | The Apache License, Version 2.0 | Embedded files |
| [HdrHistogram-2.1.12.jar](https://repo.maven.apache.org/maven2/org/hdrhistogram/HdrHistogram/2.1.12/) | Public Domain, per Creative Commons CC0 / BSD-2-Clause | Bundled upstream |
| [hkdf-1.1.0.jar](https://repo.maven.apache.org/maven2/at/favre/lib/hkdf/1.1.0/) | Apache License, Version 2.0 | Bundled upstream |
| [jackson-annotations-2.18.13.jar](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-annotations/2.18.13/) | The Apache Software License, Version 2.0 | Embedded files |
| [jackson-core-2.18.13.jar](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.18.13/) | The Apache Software License, Version 2.0 | Embedded files |
| [jackson-databind-2.18.13.jar](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.18.13/) | The Apache Software License, Version 2.0 | Embedded files |
| [java-driver-core-4.19.4.jar](https://repo.maven.apache.org/maven2/org/apache/cassandra/java-driver-core/4.19.4/) | Apache 2 | Embedded files |
| [java-driver-guava-shaded-4.19.4.jar](https://repo.maven.apache.org/maven2/org/apache/cassandra/java-driver-guava-shaded/4.19.4/) | Apache 2 | Bundled upstream |
| [java-keyring-1.0.4.jar](https://repo.maven.apache.org/maven2/com/github/javakeyring/java-keyring/1.0.4/) | BSD-3 | Bundled upstream |
| [jffi-1.3.9-native.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jffi/1.3.9/) | The Apache Software License, Version 2.0 | Bundled upstream |
| [jffi-1.3.9.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jffi/1.3.9/) | The Apache Software License, Version 2.0 | Bundled upstream |
| [jkeychain-1.1.0.jar](https://repo.maven.apache.org/maven2/pt/davidafsilva/apple/jkeychain/1.1.0/) | BSD 2-Clause License | Embedded files |
| [jna-5.13.0.jar](https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.13.0/) | LGPL-2.1-or-later / Apache-2.0 | Embedded files and libffi notice |
| [jna-platform-5.13.0.jar](https://repo.maven.apache.org/maven2/net/java/dev/jna/jna-platform/5.13.0/) | LGPL-2.1-or-later / Apache-2.0 | Embedded files |
| [jnr-a64asm-1.0.0.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-a64asm/1.0.0/) | The Apache Software License, Version 2.0 | Bundled upstream |
| [jnr-constants-0.10.3.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-constants/0.10.3/) | The Apache Software License, Version 2.0 | Bundled upstream |
| [jnr-ffi-2.2.11.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-ffi/2.2.11/) | The Apache Software License, Version 2.0 | Bundled upstream |
| [jnr-posix-3.1.15.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-posix/3.1.15/) | Eclipse Public License - v 2.0 / GNU General Public License Version 2 / GNU Lesser General Public License Version 2.1 | Bundled upstream |
| [jnr-x86asm-1.0.2.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-x86asm/1.0.2/) | MIT License | Bundled upstream |
| [metrics-core-4.1.18.jar](https://repo.maven.apache.org/maven2/io/dropwizard/metrics/metrics-core/4.1.18/) | Apache License 2.0 | Bundled upstream |
| [native-protocol-1.5.2.jar](https://repo.maven.apache.org/maven2/com/datastax/oss/native-protocol/1.5.2/) | Apache 2 | Bundled upstream |
| [netty-buffer-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-buffer/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [netty-codec-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-codec/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [netty-common-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-common/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [netty-handler-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-handler/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [netty-resolver-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-resolver/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [netty-transport-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-transport/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [netty-transport-native-unix-common-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-transport-native-unix-common/4.1.142.Final/) | Apache License, Version 2.0 | Bundled upstream |
| [reactive-streams-1.0.3.jar](https://repo.maven.apache.org/maven2/org/reactivestreams/reactive-streams/1.0.3/) | CC0 | Bundled upstream |
| [rsyntaxtextarea-3.5.4.jar](https://repo.maven.apache.org/maven2/com/fifesoft/rsyntaxtextarea/3.5.4/) | BSD-3-Clause | Embedded files |
| [secret-service-1.8.1-jdk17.jar](https://repo.maven.apache.org/maven2/de/swiesend/secret-service/1.8.1-jdk17/) | MIT License | Bundled upstream |
| [slf4j-api-2.0.7.jar](https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.7/) | MIT License | Embedded files |
| [sqlite-jdbc-3.55.0.0.jar](https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.55.0.0/) | The Apache Software License, Version 2.0 | Embedded files |
