# Dependency notice review

[Home](../README.md) · [Third-party notices](../THIRD_PARTY_NOTICES.md) · [Hashes](dependencies.csv)

The 0.16.0 inventory matches all 45 local Maven license declarations and JAR hashes. Of these libraries, 14 contain notice files and 31 need upstream review. The build checks declarations and hashes on each run. It cannot determine whether all required notices are present.

## Source archive checks

The 31 entries marked **Check upstream** correspond to 30 Maven Central source archives because both jffi packages share their sources. None of those archives had a standalone LICENSE, NOTICE, COPYING or COPYRIGHT file under those names. Source comments alone do not establish completeness.

- Review upstream project files first for dbus-java, metrics-core and secret-service. The sampled Java headers contained no license or copyright markers.
- Check individual copyright headers for ASM, Netty, Guava and JNR. The JAR inventory lists the top-level declaration only.
- Review native jffi and the Java runtime separately for each platform. Keep the runtime legal directory in the installed application.

## Inventory

These links point to Maven Central artifact directories for the exact versions.
Inspect the POM, source distribution and upstream notices before publication.
The extraction result is a packaging check, not a license compatibility determination.
Review shaded Java code, native binaries and bundled Java runtimes separately.

| Artifact and upstream files | Declared terms | Local JAR check |
| --- | --- | --- |
| [asm-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm/9.2/) | BSD-3-Clause | Check upstream |
| [asm-analysis-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-analysis/9.2/) | BSD-3-Clause | Check upstream |
| [asm-commons-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-commons/9.2/) | BSD-3-Clause | Check upstream |
| [asm-tree-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-tree/9.2/) | BSD-3-Clause | Check upstream |
| [asm-util-9.2.jar](https://repo.maven.apache.org/maven2/org/ow2/asm/asm-util/9.2/) | BSD-3-Clause | Check upstream |
| [autocomplete-3.3.2.jar](https://repo.maven.apache.org/maven2/com/fifesoft/autocomplete/3.3.2/) | BSD-3-Clause | Check upstream |
| [commons-codec-1.18.0.jar](https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.18.0/) | Apache-2.0 | Embedded files |
| [commons-csv-1.14.0.jar](https://repo.maven.apache.org/maven2/org/apache/commons/commons-csv/1.14.0/) | Apache-2.0 | Embedded files |
| [commons-io-2.18.0.jar](https://repo.maven.apache.org/maven2/commons-io/commons-io/2.18.0/) | Apache-2.0 | Embedded files |
| [config-1.4.1.jar](https://repo.maven.apache.org/maven2/com/typesafe/config/1.4.1/) | Apache-2.0 | Check upstream |
| [dbus-java-core-4.2.1.jar](https://repo.maven.apache.org/maven2/com/github/hypfvieh/dbus-java-core/4.2.1/) | MIT License | Check upstream |
| [dbus-java-transport-native-unixsocket-4.2.1.jar](https://repo.maven.apache.org/maven2/com/github/hypfvieh/dbus-java-transport-native-unixsocket/4.2.1/) | MIT License | Check upstream |
| [flatlaf-3.8.jar](https://repo.maven.apache.org/maven2/com/formdev/flatlaf/3.8/) | The Apache License, Version 2.0 | Embedded files |
| [HdrHistogram-2.1.12.jar](https://repo.maven.apache.org/maven2/org/hdrhistogram/HdrHistogram/2.1.12/) | Public Domain, per Creative Commons CC0 / BSD-2-Clause | Check upstream |
| [hkdf-1.1.0.jar](https://repo.maven.apache.org/maven2/at/favre/lib/hkdf/1.1.0/) | Apache License, Version 2.0 | Check upstream |
| [jackson-annotations-2.18.13.jar](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-annotations/2.18.13/) | The Apache Software License, Version 2.0 | Embedded files |
| [jackson-core-2.18.13.jar](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.18.13/) | The Apache Software License, Version 2.0 | Embedded files |
| [jackson-databind-2.18.13.jar](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.18.13/) | The Apache Software License, Version 2.0 | Embedded files |
| [java-driver-core-4.19.4.jar](https://repo.maven.apache.org/maven2/org/apache/cassandra/java-driver-core/4.19.4/) | Apache 2 | Embedded files |
| [java-driver-guava-shaded-4.19.4.jar](https://repo.maven.apache.org/maven2/org/apache/cassandra/java-driver-guava-shaded/4.19.4/) | Apache 2 | Check upstream |
| [java-keyring-1.0.4.jar](https://repo.maven.apache.org/maven2/com/github/javakeyring/java-keyring/1.0.4/) | BSD-3 | Check upstream |
| [jffi-1.3.9-native.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jffi/1.3.9/) | The Apache Software License, Version 2.0 | Check upstream |
| [jffi-1.3.9.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jffi/1.3.9/) | The Apache Software License, Version 2.0 | Check upstream |
| [jkeychain-1.1.0.jar](https://repo.maven.apache.org/maven2/pt/davidafsilva/apple/jkeychain/1.1.0/) | BSD 2-Clause License | Embedded files |
| [jna-5.13.0.jar](https://repo.maven.apache.org/maven2/net/java/dev/jna/jna/5.13.0/) | LGPL-2.1-or-later / Apache-2.0 | Embedded files |
| [jna-platform-5.13.0.jar](https://repo.maven.apache.org/maven2/net/java/dev/jna/jna-platform/5.13.0/) | LGPL-2.1-or-later / Apache-2.0 | Embedded files |
| [jnr-a64asm-1.0.0.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-a64asm/1.0.0/) | The Apache Software License, Version 2.0 | Check upstream |
| [jnr-constants-0.10.3.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-constants/0.10.3/) | The Apache Software License, Version 2.0 | Check upstream |
| [jnr-ffi-2.2.11.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-ffi/2.2.11/) | The Apache Software License, Version 2.0 | Check upstream |
| [jnr-posix-3.1.15.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-posix/3.1.15/) | Eclipse Public License - v 2.0 / GNU General Public License Version 2 / GNU Lesser General Public License Version 2.1 | Check upstream |
| [jnr-x86asm-1.0.2.jar](https://repo.maven.apache.org/maven2/com/github/jnr/jnr-x86asm/1.0.2/) | MIT License | Check upstream |
| [metrics-core-4.1.18.jar](https://repo.maven.apache.org/maven2/io/dropwizard/metrics/metrics-core/4.1.18/) | Apache License 2.0 | Check upstream |
| [native-protocol-1.5.2.jar](https://repo.maven.apache.org/maven2/com/datastax/oss/native-protocol/1.5.2/) | Apache 2 | Check upstream |
| [netty-buffer-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-buffer/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [netty-codec-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-codec/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [netty-common-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-common/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [netty-handler-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-handler/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [netty-resolver-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-resolver/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [netty-transport-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-transport/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [netty-transport-native-unix-common-4.1.142.Final.jar](https://repo.maven.apache.org/maven2/io/netty/netty-transport-native-unix-common/4.1.142.Final/) | Apache License, Version 2.0 | Check upstream |
| [reactive-streams-1.0.3.jar](https://repo.maven.apache.org/maven2/org/reactivestreams/reactive-streams/1.0.3/) | CC0 | Check upstream |
| [rsyntaxtextarea-3.5.4.jar](https://repo.maven.apache.org/maven2/com/fifesoft/rsyntaxtextarea/3.5.4/) | BSD-3-Clause | Embedded files |
| [secret-service-1.8.1-jdk17.jar](https://repo.maven.apache.org/maven2/de/swiesend/secret-service/1.8.1-jdk17/) | MIT License | Check upstream |
| [slf4j-api-2.0.7.jar](https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.7/) | MIT License | Embedded files |
| [sqlite-jdbc-3.55.0.0.jar](https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.55.0.0/) | The Apache Software License, Version 2.0 | Embedded files |
