# Gzip

RFC 1952 gzip, exposed as `io.nasumilu.compression.gzip.GzipOptions` and `GzipDecompressOptions`. Both types ship in `compression-api` and use `java.util.zip.Deflater` and `Inflater`. This engine loads no native library and does not need `--enable-native-access`.

Each `compress` call writes one gzip member: a 10-byte header, a raw deflate body (`Deflater` nowrap mode), and an 8-byte trailer. The header bytes are fixed:

| Offset | Value | Meaning |
| --- | --- | --- |
| 0–1 | `1F 8B` | Gzip magic number |
| 2 | `8` | Compression method, deflate |
| 3 | `0` | Flags. The member carries no text hint, header CRC, extra field, file name, or comment |
| 4–7 | `0` | Modification time |
| 8 | `0` | Extra flags. The level is not written into this byte |
| 9 | `255` | Operating system. RFC 1952 defines `255` as unknown |

The trailer is little-endian. The first four bytes are the CRC32 of the uncompressed input, from `java.util.zip.CRC32`. The next four bytes are the uncompressed length modulo `2^32` (ISIZE).

The engine holds one `Deflater` or `Inflater` and is for one thread at a time. `close()` ends that object. A second `close()` returns immediately. A `compress` or `decompress` call after `close()` throws `IllegalStateException`. A cleaner also ends the JDK object when `close` is skipped.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:compression-api:1.0.0` |
| JPMS module | `nasumilu.compression` |
| Native access | None |
| Package | `io.nasumilu.compression.gzip` |

```java
module com.example.app {
    requires nasumilu.compression;
}
```

## Compression options

`Compressor.with(GzipOptions.class)` returns a builder. The only option has a default, so it is not required. `build()` copies the level into a compressor that writes one member per `compress` call. A zero-length input still writes a complete member for empty content.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `level(int)` | Deflate effort. Accepted values are `-1` and `0` through `9`. `-1` is `Deflater.DEFAULT_COMPRESSION`, which the JDK treats as level `6`. `0` stores the payload in deflate blocks. `1` is the fastest deflate setting and `9` spends more CPU for a smaller result. The level changes the deflate blocks. The 10-byte header stays the same, including extra flags `0`. | `-1` (JDK level `6`) | no | yes |

`level` throws `IllegalArgumentException` when the value is outside `-1` and `0` through `9`. The message starts with `GZIP compression level must be between -1 and 9: `. A `null` argument to `compress` throws `NullPointerException`. If the deflater returns no bytes before the member is finished, `compress` throws `IllegalStateException`. A `MemorySegment` or mapped file longer than `Integer.MAX_VALUE` bytes throws `IllegalStateException`, because the bytes are read through a `ByteBuffer`.

## Decompression options

`Decompressor.with(GzipDecompressOptions.class)` returns a builder. The level is stored in the deflate blocks.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `verifyChecksum(boolean)` | When `true`, the CRC32 of the inflated bytes must equal the trailer CRC32, and the inflated length modulo `2^32` must equal ISIZE. A mismatch throws `IllegalArgumentException`. When `false`, those two checks are skipped. Header parsing and deflate errors stay the same. The 2-byte header CRC, when a member has one, is skipped either way. | `true` | no | yes |

Each `decompress` call reads one gzip member. A zero-length buffer returns an empty result. Any other buffer shorter than `18` bytes throws `IllegalArgumentException`. The first two bytes must be `1F 8B` and the compression method must be `8`. The decoder skips the modification time, extra flags, and operating-system byte. When the flag byte requests them, it also skips an extra field, a NUL-terminated file name, a NUL-terminated comment, and a 2-byte header CRC. The bytes between the header and the trailer are inflated as one raw deflate stream. A truncated deflate stream, a preset dictionary, or a `DataFormatException` throws `IllegalArgumentException`.

## Basic usage

This example writes one gzip member at level `6` and checks the trailer on the way back.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.gzip.GzipDecompressOptions;
import io.nasumilu.compression.gzip.GzipOptions;

import java.nio.charset.StandardCharsets;

public final class GzipExample {
    public static byte[] compress(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        try (Compressor compressor = Compressor.with(GzipOptions.class)
                .level(6)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(GzipDecompressOptions.class)
                .verifyChecksum(true)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

The default compressor uses level `-1`, which the JDK treats as level `6`, and the default decompressor checks the trailer:

```java
try (Compressor compressor = Compressor.with(GzipOptions.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
