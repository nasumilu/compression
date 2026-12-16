# Zlib

RFC 1950 zlib and raw RFC 1951 deflate, exposed as `io.nasumilu.compression.zlib.ZlibOptions`, `ZlibStrategy`, and `ZlibDecompressOptions`. These types ship in `compression-api` and use `java.util.zip.Deflater` and `Inflater`. This engine loads no native library and does not need `--enable-native-access`.

With `nowrap` `false`, each `compress` call writes one RFC 1950 zlib member: a CMF/FLG header, a deflate body, and an Adler-32 trailer. With `nowrap` `true`, each call writes a raw RFC 1951 deflate stream and omits that header and trailer. A decompressor must use the same `nowrap` value. A mismatch fails while the stream is inflated.

The engine holds one `Deflater` or `Inflater` and is for one thread at a time. `close()` ends that object. A second `close()` returns immediately. A `compress` or `decompress` call after `close()` throws `IllegalStateException`. A cleaner also ends the JDK object when `close` is skipped.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:compression-api:1.0.0` |
| JPMS module | `nasumilu.compression` |
| Native access | None |
| Package | `io.nasumilu.compression.zlib` |

```java
module com.example.app {
    requires nasumilu.compression;
}
```

## Compression options

`Compressor.with(ZlibOptions.class)` returns a builder. Every option has a default, so none of them are required. `build()` copies the level, strategy, and wrapper mode into a compressor that writes one stream per `compress` call. The strategy is stored on the engine and kept across `Deflater.reset()`. A zero-length input still writes a complete stream for empty content.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `level(int)` | Deflate effort. Accepted values are `-1` and `0` through `9`. `-1` is `Deflater.DEFAULT_COMPRESSION`, which the JDK treats as level `6`. `0` stores the payload. `1` is the fastest deflate setting and `9` spends more CPU for a smaller result. | `-1` (JDK level `6`) | no | yes |
| `strategy(ZlibStrategy)` | Deflate strategy passed to `Deflater.setStrategy`. See the table below. The strategy is a compression setting. The decompressor reads the blocks from the stream and has no strategy setter. | `ZlibStrategy.DEFAULT` | no | yes |
| `nowrap(boolean)` | When `false`, each call writes an RFC 1950 zlib member. When `true`, each call writes a raw RFC 1951 deflate stream. `ZlibDecompressOptions.nowrap` must use the same value. | `false` | no | yes |

`level` throws `IllegalArgumentException` when the value is outside `-1` and `0` through `9`. The message starts with `Zlib compression level must be between -1 and 9: `. `strategy` throws `NullPointerException` when the argument is `null`. The message is `strategy must not be null`. A `null` argument to `compress` throws `NullPointerException`. If the deflater returns no bytes before the stream is finished, `compress` throws `IllegalStateException`. A `MemorySegment` or mapped file longer than `Integer.MAX_VALUE` bytes throws `IllegalStateException`, because the bytes are read through a `ByteBuffer`.

### Strategy values

| Value | Effect |
| --- | --- |
| `ZlibStrategy.DEFAULT` | `Deflater.DEFAULT_STRATEGY`. Balances LZ77 string matching and Huffman coding. |
| `ZlibStrategy.FILTERED` | `Deflater.FILTERED`. Favors Huffman coding over long string matches. It suits values a predictor has already made small, such as PNG scanline filters. |
| `ZlibStrategy.HUFFMAN_ONLY` | `Deflater.HUFFMAN_ONLY`. Encodes literals with Huffman coding and does no LZ77 string matching. |

## Decompression options

`Decompressor.with(ZlibDecompressOptions.class)` returns a builder. Level and strategy are stored in the deflate blocks.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `nowrap(boolean)` | When `false`, the input is an RFC 1950 zlib member and the inflater checks the Adler-32 trailer. When `true`, the input is a raw RFC 1951 deflate stream. The value must match the stream that was written. | `false` | no | yes |

Each `decompress` call reads one stream. A zero-length buffer returns an empty result. A truncated stream, a preset dictionary, bytes left after the inflater finishes, or a `DataFormatException` throws `IllegalArgumentException`. One call reads one stream. Bytes after that stream are rejected, so a buffer of concatenated members fails.

## Basic usage

This example writes an RFC 1950 zlib member at level `6` with the default strategy, then reads it back with the same wrapper.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.zlib.ZlibDecompressOptions;
import io.nasumilu.compression.zlib.ZlibOptions;
import io.nasumilu.compression.zlib.ZlibStrategy;

import java.nio.charset.StandardCharsets;

public final class ZlibExample {
    public static byte[] compress(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        try (Compressor compressor = Compressor.with(ZlibOptions.class)
                .level(6)
                .strategy(ZlibStrategy.DEFAULT)
                .nowrap(false)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(ZlibDecompressOptions.class)
                .nowrap(false)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

Raw deflate uses `nowrap(true)` on both sides:

```java
try (Compressor compressor = Compressor.with(ZlibOptions.class)
        .nowrap(true)
        .build();
     Decompressor decompressor = Decompressor.with(ZlibDecompressOptions.class)
             .nowrap(true)
             .build()) {
    byte[] compressed = compressor.compress(raw);
    byte[] restored = decompressor.decompress(compressed);
}
```

The default compressor is level `-1` (JDK level `6`), `ZlibStrategy.DEFAULT`, and an RFC 1950 wrapper:

```java
try (Compressor compressor = Compressor.with(ZlibOptions.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
