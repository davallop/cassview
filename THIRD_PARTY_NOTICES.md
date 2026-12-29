# Third-party notices

CassView's [Apache 2.0 license](LICENSE) covers its own code.
The libraries in [the runtime inventory](docs/dependencies.csv)
retain their respective terms. The inventory includes artifact names,
declared licenses and SHA-256 digests.

In an installed application, look under `app/third-party/` on Windows or
`lib/app/third-party/` on Linux. Folders named after JARs contain their
embedded notices. For libraries with supplemental files, `upstream/libraries.tsv`
maps each JAR to its notice folder. `upstream/sources.tsv` records the SHA-256,
relative filename and original source for each additional file.

The JNA and jffi folders include their respective libffi notices. The Linux
AppImage also contains its runtime license under `third-party/appimage/LICENSE`.

The original JARs remain intact in the application's `lib` directory.
The Java runtime has its own `legal` directory. Some projects offer multiple
licenses or include native or shaded code. An upstream notice may also
describe optional dependencies that CassView does not bundle.

Apache Cassandra is a trademark of the Apache Software Foundation.
CassView is an independent project.
