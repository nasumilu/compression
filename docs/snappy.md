# Snappy

[Snappy](https://github.com/google/snappy) 1.3.1, exposed as `io.nasumilu.compression.snappy.SnappyOptions` and `SnappyDecompressOptions`. The Maven artifact is `snappy-compression` 1.3.0.

Each `compress` call writes one raw Snappy block: a little-endian varint of the uncompressed length (one to five bytes), then literals and backreferences. The block carries no checksum. The optional Snappy framing format is a different layout. Its first chunk is a stream identifier and its data chunks carry checksums. A buffer in that layout fails decompression. `close()` returns immediately: each call allocates its scratch in a confined arena and releases that arena before it returns.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:snappy-compression:1.3.0` |
| Bundled library | Snappy 1.3.1 |
| JPMS module | `nasumilu.snappy.compression` |
| Native access | `--enable-native-access=nasumilu.snappy.compression` |
| Package | `io.nasumilu.compression.snappy` |

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.snappy.compression;
}
```

## Compression options

`Compressor.with(SnappyOptions.class)` returns a builder. `build()` is the only method. The encoder has no quality, window, checksum, or thread setter.

| Setting | Description | Value |
| --- | --- | --- |
| Level | Snappy compression level. This is the library default. | `1` |
| Match search | Distance the encoder searches for matches. | 64 KiB |
| Format | Little-endian varint uncompressed length, then literals and backreferences. | Raw block |
| Checksum | The block carries no checksum. | None |

A `null` argument throws `NullPointerException`. Compressing a zero-length input writes a one-byte block whose value is the varint `0`. An uncompressed length above `4294967295` bytes (`2^32 - 1`) cannot be stored in the preamble, and `compress` then throws `IllegalStateException`. Any other native compress failure throws `IllegalStateException` and includes the Snappy status code.

| Status | Name |
| --- | --- |
| `0` | `SNAPPY_OK` |
| `1` | `SNAPPY_INVALID_INPUT` |
| `2` | `SNAPPY_BUFFER_TOO_SMALL` |

## Decompression options

`Decompressor.with(SnappyDecompressOptions.class)` returns a builder. The uncompressed length comes from the block preamble. `build()` logs `validateBuffer` at `INFO` on the logger `io.nasumilu.compression.snappy.SnappyDecompressOptions`.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `validateBuffer(boolean)` | When `true`, `snappy_validate_compressed_buffer` scans the block before the output is allocated. The scan takes time proportional to the compressed length and is usually at least four times faster than decoding. A block that cannot be decoded throws `IllegalArgumentException` before the output buffer is allocated. When `false`, `decompress` reads the uncompressed length from the preamble, allocates that many bytes, and then decodes the body. A preamble can name a length up to `4294967295` bytes. A block that fails to decode still throws `IllegalArgumentException`, after that allocation. | `true` | no | yes |

A `null` argument throws `NullPointerException`. A zero-length compressed buffer decompresses to an empty result. A block that fails validation throws `IllegalArgumentException` with the text `Invalid or corrupted Snappy buffer` and the status code. A preamble that cannot be read throws `IllegalArgumentException` with the text `Failed to read Snappy uncompressed length` and the status code. A decode failure throws `IllegalArgumentException` with the text `Snappy decompression failed` and the status code.

## Basic usage

This example writes one raw Snappy block and reads it back after a validation scan.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.snappy.SnappyDecompressOptions;
import io.nasumilu.compression.snappy.SnappyOptions;

import java.nio.charset.StandardCharsets;

public final class SnappyExample {
    public static byte[] compress(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        try (Compressor compressor = Compressor.with(SnappyOptions.class)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(SnappyDecompressOptions.class)
                .validateBuffer(true)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

Skipping the scan allocates the output from the preamble length and then decodes:

```java
try (Decompressor decompressor = Decompressor.with(SnappyDecompressOptions.class)
        .validateBuffer(false)
        .build()) {
    byte[] restored = decompressor.decompress(compressed);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
