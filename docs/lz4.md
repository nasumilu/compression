# LZ4

[LZ4](https://github.com/lz4/lz4) 1.11.1 frame format, exposed as `io.nasumilu.compression.lz4.Lz4Options` and `Lz4DecompressOptions`.

The binding writes and reads an LZ4 frame (`LZ4F`), including the frame header, blocks, and the optional checksums. The frame magic number is `0x184D2204`, the same format the `lz4` command-line tool reads and writes. A raw LZ4 block uses a different layout. When the input length is greater than zero, the compressor stores that length in the frame header. The compressor holds no native context between calls, so `close()` on the compressor returns immediately. `Lz4DecompressOptions.build()` creates one `LZ4F` decompression context, and `close()` on the decompressor frees it. A `decompress` call after `close()` throws `IllegalStateException`.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:lz4-compression:1.11.1` |
| JPMS module | `nasumilu.lz4.compression` |
| Native access | `--enable-native-access=nasumilu.lz4.compression` |
| Package | `io.nasumilu.compression.lz4` |

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.lz4.compression;
}
```

## Compression options

`Compressor.with(Lz4Options.class)` returns a builder. Every option has a default, so none of them are required. The frame records the checksum, block mode, and block size. The decompressor reads those from the frame.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `level(int)` | Compression effort passed to `LZ4F_compressFrame`. Accepted values are `0` through `12`. `LZ4F` uses fast LZ4 when the level is below `LZ4HC_CLEVEL_MIN` (`2`) and LZ4HC from that level upward. `0` and `1` select fast LZ4 with acceleration `1`. `2` selects the fastest LZ4HC mode (`LZ4HC_CLEVEL_MIN`). `3` through `9` trade speed for ratio. `9` is `LZ4HC_CLEVEL_DEFAULT`. `10` through `12` use the optimal parser and are the slowest. `10` is `LZ4HC_CLEVEL_OPT_MIN` and `12` is `LZ4HC_CLEVEL_MAX`. | `0` | no | yes |
| `checksum(boolean)` | When `true`, the frame ends with an xxHash32 of the uncompressed payload. The decompressor checks it unless `skipChecksums(true)` is set. | `true` | no | yes |
| `blockChecksum(boolean)` | When `true`, each compressed block is followed by an xxHash32 of that block. | `false` | no | yes |
| `independentBlocks(boolean)` | When `true`, each block is compressed on its own (`LZ4F_blockIndependent`). When `false`, blocks are linked (`LZ4F_blockLinked`). Linked blocks usually compress small blocks better. Independent blocks can be decoded separately. | `true` | no | yes |
| `blockSize(Lz4BlockSize)` | Maximum uncompressed size of one frame block. Larger blocks can improve ratio and use more memory on both sides. | `Lz4BlockSize.DEFAULT` | no | yes |

`level` throws `IllegalArgumentException` outside `0` through `12`. `blockSize` throws `NullPointerException` when the argument is `null`.

### Block size values

| Value | Maximum block size |
| --- | --- |
| `Lz4BlockSize.DEFAULT` | 64 KB. Same size as `MAX_64KB`. This is the LZ4 frame default. |
| `Lz4BlockSize.MAX_64KB` | 64 KB |
| `Lz4BlockSize.MAX_256KB` | 256 KB |
| `Lz4BlockSize.MAX_1MB` | 1 MB |
| `Lz4BlockSize.MAX_4MB` | 4 MB |

## Decompression options

`Decompressor.with(Lz4DecompressOptions.class)` returns a builder. Level, block size, block mode, and the checksum flags come from the frame. When the header stores a content size, `decompress` allocates that many bytes and decodes the frame in one step. When the header omits the content size, `decompress` grows an output buffer while it decodes. Frames written by `Lz4Options` store the content size whenever the input length is greater than zero. A zero-length compressed buffer decompresses to an empty result. An `LZ4F` error, including a failed checksum and a buffer that is not an LZ4 frame, throws `IllegalArgumentException` and includes the name from `LZ4F_getErrorName`. `build()` throws `IllegalArgumentException` when `LZ4F_createDecompressionContext` fails.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `skipChecksums(boolean)` | When `true`, frame and block xxHash32 values are not verified. That skips the check and is faster. When `false`, a checksum that does not match the payload throws `IllegalArgumentException`. | `false` | no | yes |

## Basic usage

This example writes an LZ4 frame at high-compression level `9`, with a 1 MB block size and both checksums, then reads it back and verifies the checksums.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.lz4.Lz4BlockSize;
import io.nasumilu.compression.lz4.Lz4DecompressOptions;
import io.nasumilu.compression.lz4.Lz4Options;

import java.nio.charset.StandardCharsets;

public final class Lz4Example {
    public static byte[] compress(String text) {
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        try (Compressor compressor = Compressor.with(Lz4Options.class)
                .level(9)
                .checksum(true)
                .blockChecksum(true)
                .independentBlocks(true)
                .blockSize(Lz4BlockSize.MAX_1MB)
                .build()) {
            return compressor.compress(raw);
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(Lz4DecompressOptions.class)
                .skipChecksums(false)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

The default compressor is fast LZ4 (level `0`), a content checksum, no per-block checksum, independent blocks, and 64 KB blocks:

```java
try (Compressor compressor = Compressor.with(Lz4Options.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
