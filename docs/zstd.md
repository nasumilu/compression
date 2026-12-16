# Zstandard

[Zstandard](https://github.com/facebook/zstd) 1.6.0, exposed as `io.nasumilu.compression.zstd.ZstdOptions` and `ZstdDecompressOptions`.

The binding writes and reads a single Zstandard frame. `ZSTD_compress2` knows the input length, and the content-size flag stays enabled, so the frame header stores the uncompressed size. `decompress` calls `ZSTD_decompressDCtx` and reads that size from the header. A frame whose header omits the uncompressed size throws `IllegalArgumentException` with the message `Zstd frame does not include uncompressed content size; streaming decompression required`. The native library is built with `ZSTD_MULTITHREAD`. `workers` above `0` starts that many worker threads, and a count above `256` is clamped to `256`. An input of 512 KiB or smaller stays on the calling thread. `close()` frees the native context. A call after `close()` throws `IllegalStateException`. One engine is for one thread at a time. A native compress failure throws `IllegalStateException` and includes the text from `ZSTD_getErrorName`.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:zstd-compression:1.6.0` |
| JPMS module | `nasumilu.zstd.compression` |
| Native access | `--enable-native-access=nasumilu.zstd.compression` |
| Package | `io.nasumilu.compression.zstd` |

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.zstd.compression;
}
```

## Compression options

`Compressor.with(ZstdOptions.class)` returns a builder. Every option has a default, so none of them are required. `build()` creates a `ZSTD_CCtx` and applies the settings. Level is checked at `build()` against the native library.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `level(int)` | Compression effort, `ZSTD_c_compressionLevel`. `build()` accepts `ZSTD_minCLevel()` through `ZSTD_maxCLevel()`. The bundled 1.6.0 library reports `-131072` through `22`. `0` selects `ZSTD_CLEVEL_DEFAULT`, which is level `3`. A negative level compresses faster and produces a weaker ratio. `1` through `19` spend more CPU for a stronger ratio as the level rises. `20` through `22` are the ultra levels and reserve more memory. | `3` | no | yes |
| `checksum(boolean)` | When `true`, the frame ends with the low 32 bits of xxHash64 over the original content. The decompressor checks a checksum that is present. A mismatch throws `IllegalArgumentException`. | `false` | no | yes |
| `workers(int)` | Worker count, `ZSTD_c_nbWorkers`. `0` keeps compression on the calling thread. A positive value starts that many workers. The bundled library clamps a count above `256` to `256`. An input of 512 KiB or smaller stays on the calling thread, which is Zstandard's minimum job size. A negative value is rejected. | `0` | no | yes |
| `longDistanceMatching(boolean)` | Long distance matching, `ZSTD_c_enableLongDistanceMatching`. `true` stores `ZSTD_ps_enable` and forces the search on. With `windowLog` left at `0`, the window starts at 128 MiB (window log `27`). Zstandard can shrink that window when the input is small. A window log set by the caller replaces that starting point. `false` stores `ZSTD_ps_auto`. Zstandard then enables the search when the strategy is `btopt` or stronger, which begins at level `16`, and the window log is at least `27`. Level `3` with an automatic window leaves the search off. | `false` | no | yes |
| `windowLog(int)` | Maximum back-reference distance, `ZSTD_c_windowLog`. The window length is `1 << windowLog` bytes: 1 KiB at `10`, 128 MiB at `27`, and 2 GiB at `31`. `0` leaves the choice to Zstandard, which picks a window from the level and the input size. A larger window can improve the ratio on a long input. Zstandard can shrink the window when the input is smaller than the configured length, and the frame header records the length that is used. `longDistanceMatching(true)` with this value still `0` starts the window at 128 MiB. | `0` | no | yes |

`workers` and `windowLog` throw `IllegalArgumentException` when the value is outside the accepted range. `level` throws `IllegalArgumentException` from `build()` when it is outside the native minimum and maximum.

## Decompression options

`Decompressor.with(ZstdDecompressOptions.class)` returns a builder. Compression level, checksum, workers, and long distance matching are frame or compressor settings. The decompressor setting is the maximum window log.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `maxWindowLog(int)` | Maximum window logarithm stored on the decompression context, `ZSTD_d_windowLogMax`. `0` skips the native call and leaves the context at window log `27` (128 MiB). Any other value must be from `10` through `31`. Zstandard applies that cap when a streaming decoder allocates its window buffer. This `decompress` call uses `ZSTD_decompressDCtx` and writes into the output buffer for that call. Set the value at least as high as the `windowLog` used to compress when a streaming decoder will read the same frame. A frame window above window log `31` fails on the shipped 64-bit libraries (`ZSTD_WINDOWLOG_MAX`). | `0` | no | yes |

A value other than `0` or outside `10` through `31` throws `IllegalArgumentException`.

## Basic usage

This example compresses with level `6`, a content checksum, and four workers, then decompresses with the default window cap.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.zstd.ZstdDecompressOptions;
import io.nasumilu.compression.zstd.ZstdOptions;

import java.nio.charset.StandardCharsets;

public final class ZstdExample {
    public static byte[] compress(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        try (Compressor compressor = Compressor.with(ZstdOptions.class)
                .level(6)
                .checksum(true)
                .workers(4)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(ZstdDecompressOptions.class)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

Long distance matching on a large buffer, with an explicit window and a matching decompress cap:

```java
try (Compressor compressor = Compressor.with(ZstdOptions.class)
        .level(5)
        .workers(4)
        .longDistanceMatching(true)
        .windowLog(27)
        .checksum(true)
        .build();
     Decompressor decompressor = Decompressor.with(ZstdDecompressOptions.class)
             .maxWindowLog(27)
             .build()) {
    byte[] compressed = compressor.compress(raw);
    byte[] restored = decompressor.decompress(compressed);
}
```

The default compressor is level `3`, no checksum, workers `0`, long distance matching on automatic (off at level `3` with an automatic window), and an automatic window:

```java
try (Compressor compressor = Compressor.with(ZstdOptions.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
