# Brotli

[Brotli](https://github.com/google/brotli) 1.2.1 (RFC 7932), exposed as `io.nasumilu.compression.brotli.BrotliOptions` and `BrotliDecompressOptions`.

Each `compress` call writes one finished Brotli stream. The stream header stores the LZ77 window length that the encoder used. The encoder mode is a hint to the compressor. `GENERIC`, `TEXT`, and `FONT` all write a stream a Brotli decoder can read. `close()` returns immediately: each call creates its encoder or decoder state and frees that state before it returns.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:brotli-compression:1.2.1` |
| JPMS module | `nasumilu.brotli.compression` |
| Native access | `--enable-native-access=nasumilu.brotli.compression` |
| Package | `io.nasumilu.compression.brotli` |

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.brotli.compression;
}
```

## Compression options

`Compressor.with(BrotliOptions.class)` returns a builder. Every option has a default, so none of them are required. `build()` copies the quality, window, and mode into the compressor and logs them at `INFO` on the logger `io.nasumilu.compression.brotli.BrotliOptions`.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `quality(int)` | Compression effort, `BROTLI_PARAM_QUALITY`. Accepted values are `0` through `11`. `0` is the fastest setting and `11` is the slowest. The builder default is `6`. The bundled encoder's `BROTLI_DEFAULT_QUALITY` constant is `11`. | `6` | no | yes |
| `windowBits(int)` | Base-2 logarithm of the LZ77 window, `BROTLI_PARAM_LGWIN`. Accepted values are `10` through `24`. The window length in bytes is `(1 << windowBits) - 16`: 1,008 bytes at `10`, 4 MiB minus 16 bytes at `22`, and 16 MiB minus 16 bytes at `24`. A larger window can copy from farther back in a long input. The encoder may shrink the window when the input is much smaller than the configured length, and the length that is used is stored in the stream header. | `22` | no | yes |
| `mode(BrotliMode)` | Encoder mode, `BROTLI_PARAM_MODE`. `forText()` selects `TEXT`. `forFont()` selects `FONT`. | `BrotliMode.GENERIC` | no | yes |

`quality` and `windowBits` throw `IllegalArgumentException` when the value is outside the accepted range. `mode` throws `NullPointerException` when the argument is `null`. A native compress failure throws `IllegalStateException`.

### Quality values

| Quality | Behavior in the bundled 1.2.1 encoder |
| --- | --- |
| `0` | One fast pass. Fixed entropy codes. |
| `1` | Two fast passes. Fixed entropy codes. |
| `2` | Fixed entropy codes. |
| `3` | Entropy codes built from the input. The input stays in one block. |
| `4` | Starts splitting the input into blocks. |
| `5`, `6` | Literal context modeling and a wider backward-reference search. `6` is the builder default. |
| `7` through `9` | Heavier literal context model. |
| `10`, `11` | Slowest backward-reference search. `11` considers longer matches and more candidates than `10`. `11` is `BROTLI_DEFAULT_QUALITY`. |

### Mode values

| Value | Effect |
| --- | --- |
| `BrotliMode.GENERIC` | Mixed or binary payloads. The encoder starts with no assumption about the bytes. |
| `BrotliMode.TEXT` | Biases literal modeling toward UTF-8 text, HTML, CSS, JavaScript, and JSON. The encoder still accepts any byte sequence. |
| `BrotliMode.FONT` | Tunes literal modeling for WOFF 2.0 font payloads. |

## Decompression options

`Decompressor.with(BrotliDecompressOptions.class)` returns a builder. `build()` is the only method. The decompressor reads the LZ77 window from the stream header. Streams written by `BrotliOptions` use a window of `10` through `24` bits, which the bundled decoder accepts under its default parameters.

A `null` argument throws `NullPointerException`. A zero-length compressed buffer decompresses to an empty result. A truncated stream, and any other decoder failure, throws `IllegalArgumentException`. The message includes the text from `BrotliDecoderErrorString` when Brotli reports one. If the decoder state cannot be allocated, `decompress` throws `OutOfMemoryError`.

## Basic usage

This example compresses UTF-8 text at quality `6` with the text mode and the default 4 MiB window, then restores it.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.brotli.BrotliDecompressOptions;
import io.nasumilu.compression.brotli.BrotliOptions;

import java.nio.charset.StandardCharsets;

public final class BrotliExample {
    public static byte[] compress(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        try (Compressor compressor = Compressor.with(BrotliOptions.class)
                .quality(6)
                .forText()
                .windowBits(22)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(BrotliDecompressOptions.class)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

The default compressor is quality `6`, window bits `22`, and `BrotliMode.GENERIC`:

```java
try (Compressor compressor = Compressor.with(BrotliOptions.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
