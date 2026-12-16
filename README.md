# Compression

Java 25 `Compressor` and `Decompressor` engines for C-Blosc, C-Blosc2, LZ4 Frame, Zstandard, Brotli, and Snappy, plus gzip (RFC 1952) and zlib (RFC 1950) implemented with `java.util.zip`. Each native codec is a JPMS module. Native libraries for Linux, macOS, and Windows (`x86_64` and `aarch64`) are packed inside those jars and loaded on first use. Gzip and zlib ship in `compression-api` and load no native library.

| Module | Artifact | Version | Guide |
| --- | --- | --- | --- |
| `nasumilu.compression` | `compression-api` | 1.0.0 | [Gzip](docs/gzip.md), [Zlib](docs/zlib.md) |
| `nasumilu.blosc.compression` | `blosc-compression` | 1.21.7 | [Blosc](docs/blosc.md) |
| `nasumilu.blosc2.compression` | `blosc2-compression` | 3.9.2 | [Blosc2](docs/blosc2.md) |
| `nasumilu.brotli.compression` | `brotli-compression` | 1.2.1 | [Brotli](docs/brotli.md) |
| `nasumilu.lz4.compression` | `lz4-compression` | 1.11.1 | [LZ4](docs/lz4.md) |
| `nasumilu.snappy.compression` | `snappy-compression` | 1.3.0 | [Snappy](docs/snappy.md) |
| `nasumilu.zstd.compression` | `zstd-compression` | 1.6.0 | [Zstandard](docs/zstd.md) |
| `nasumilu.compression.tck` | `compression-tck` | 1.0.0 | [TCK](docs/tck.md) |

Group id for every artifact is `io.nasumilu`. Codec artifact versions follow the bundled native library, except `snappy-compression` 1.3.0, which bundles Snappy 1.3.1. `compression-tck` is a test-scoped contract suite.

Option reference for each engine, including defaults and a complete example:

- [Gzip options](docs/gzip.md)
- [Zlib options](docs/zlib.md)
- [Blosc options](docs/blosc.md)
- [Blosc2 options](docs/blosc2.md)
- [Brotli options](docs/brotli.md)
- [LZ4 options](docs/lz4.md)
- [Snappy options](docs/snappy.md)
- [Zstandard options](docs/zstd.md)
- [Contract tests](docs/tck.md)

`mvn verify` writes aggregated Javadoc to [docs/apidocs/index.html](docs/apidocs/index.html). The TCK module is left out of that aggregate.

## Requirements

- Java 25.
- The engine's module on the module path, together with `compression-api` and `org.jspecify`. Maven pulls those in transitively. Gzip and zlib need only `compression-api`.
- Native access for each native codec module. Foreign memory and `System.load` are restricted calls on Java 25. Gzip and zlib need no native-access flag.

```text
--enable-native-access=nasumilu.zstd.compression
```

Add a module name for every native codec you resolve. A missing provider fails at `Compressor.with` or `Decompressor.with` with `IllegalArgumentException`. An unsupported OS or architecture fails when that codec's native library loads.

On the module path, each module's `provides` clauses register the providers. On the classpath, `ServiceLoader` reads `META-INF/services` in the same jars.

## Maven

```xml
<dependency>
    <groupId>io.nasumilu</groupId>
    <artifactId>zstd-compression</artifactId>
    <version>1.6.0</version>
</dependency>
```

Swap the artifact id and version for another native codec. Gzip and zlib use `compression-api` at `1.0.0`. A modular application also declares the modules it uses:

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.zstd.compression;
}
```

Gzip and zlib need only `requires nasumilu.compression`.

## Basic usage

`Compressor.with` and `Decompressor.with` look up the service provider for an options class, return a builder, and `build()` creates the engine. Every setter is optional. `build()` with no setters uses the defaults in the codec guide.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.zstd.ZstdDecompressOptions;
import io.nasumilu.compression.zstd.ZstdOptions;

public final class RoundTrip {
    public static byte[] compress(byte[] raw) {
        try (Compressor compressor = Compressor.with(ZstdOptions.class)
                .level(6)
                .checksum(true)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(ZstdDecompressOptions.class).build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

The same engines accept four input shapes:

| Method | Input | Result |
| --- | --- | --- |
| `compress(byte[])` / `decompress(byte[])` | A byte array | A new byte array |
| `compress(ByteBuffer)` / `decompress(ByteBuffer)` | The bytes between `position` and `limit` | A direct buffer, flipped and ready to read. The input buffer's position moves to its limit |
| `compress(MemorySegment, Arena)` / `decompress(MemorySegment, Arena)` | An off-heap segment | A segment allocated in the arena you pass |
| `compress(Path, Path)` / `decompress(Path, Path)` | A file | The destination file, created or truncated. Throws `IOException` |

`null` arguments throw `NullPointerException`. A compressed buffer the codec cannot read throws `IllegalArgumentException`.

`close()` releases a resource when the engine holds one, and a later `compress` or `decompress` call then throws `IllegalStateException`. Prefer try-with-resources.

| Engine | `close()` |
| --- | --- |
| Blosc v1, Brotli, Snappy, and the LZ4 compressor | Returns immediately. Each call allocates its native state and releases it before returning |
| LZ4 decompressor | Frees the `LZ4F` decompression context created at `build()` |
| Blosc2 | Frees the native compression or decompression context |
| Zstandard | Frees the `ZSTD_CCtx` or `ZSTD_DCtx`. One engine is for one thread at a time |
| Gzip and zlib | Ends the `Deflater` or `Inflater`. A second `close()` returns immediately. One engine is for one thread at a time |

Gzip and zlib also reject a `MemorySegment` or mapped file longer than `Integer.MAX_VALUE` bytes, because those bytes are read through a `ByteBuffer`.

## Contract tests

`compression-tck` is a JUnit Jupiter suite. A codec test extends `AbstractCompressionContractTest` and supplies one compressor and one decompressor. The five inherited tests round-trip a byte array, a direct buffer, a heap buffer, an off-heap segment, and a pair of files. See [docs/tck.md](docs/tck.md).

```xml
<dependency>
    <groupId>io.nasumilu</groupId>
    <artifactId>compression-tck</artifactId>
    <version>1.0.0</version>
    <scope>test</scope>
</dependency>
```

## Build from source

Codec modules compile the native library with Zig and generate Panama bindings with `jextract` during `generate-sources`. Both tools must be on `PATH` (`zig` and `jextract`). Override the executables with `-Dzig.bin` and `-Djextract.bin`.

```bash
mvn verify
```

## License

The Java sources are under the [MIT License](LICENSE). Copyright (c) 2026 Michael Lucas.

Native libraries built from the Git submodules keep their own licenses. The list, including code that is compiled into the jars and code that is only present in a submodule checkout, is in [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).
