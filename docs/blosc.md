# Blosc

[C-Blosc](https://github.com/Blosc/c-blosc) 1.21.7, exposed as `io.nasumilu.compression.blosc.BloscOptions` and `BloscDecompressOptions`.

Blosc splits the input into blocks, optionally shuffles bytes or bits so equal-typed values sit next to each other, then compresses each block with an internal codec. The frame format is Blosc1. A single input larger than `Integer.MAX_VALUE - 16` bytes is rejected.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:blosc-compression:1.21.7` |
| JPMS module | `nasumilu.blosc.compression` |
| Native access | `--enable-native-access=nasumilu.blosc.compression` |
| Package | `io.nasumilu.compression.blosc` |

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.blosc.compression;
}
```

## Compression options

`Compressor.with(BloscOptions.class)` returns a builder. Every option has a default, so none of them are required. `build()` copies the current settings into a `Compressor`.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `level(int)` | Compression effort for the selected codec. Accepted values are `0` through `9`. `0` stores the block without compressing it. `9` is the strongest setting. | `5` | no | yes |
| `shuffle(BloscShuffle)` | Filter applied before the codec. `noShuffle()`, `byteShuffle()`, and `bitShuffle()` set `NONE`, `BYTE`, and `BIT`. Byte shuffle groups bytes of the same significance. Bit shuffle does the same at bit granularity and costs more CPU. Shuffle runs only when `typeSize` is from `2` through `255`. | `BloscShuffle.BYTE` | no | yes |
| `typeSize(int)` | Width, in bytes, of one element in the input. Accepted values are `1` through `255`. Use `4` for `int` and `float`, `8` for `long` and `double`. The shuffle filter uses this width. | `1` | no | yes |
| `codec(BloscCodec)` | Codec that compresses each block. `useBloscLZ()`, `useLZ4()`, `useLZ4HC()`, `useZlib()`, and `useZstd()` select `BLOSCLZ`, `LZ4`, `LZ4HC`, `ZLIB`, and `ZSTD`. The bundled library is built with all five. | `BloscCodec.BLOSCLZ` | no | yes |
| `blockSize(int)` | Block size in bytes. `0` lets Blosc pick a size. Any negative value is rejected. | `0` | no | yes |
| `threads(int)` | Worker threads inside one `compress` call. Accepted values are `1` through `256`. A count above `256` is rejected by C-Blosc when compression runs (`BLOSC_MAX_THREADS`). | `1` | no | yes |

`level`, `typeSize`, `blockSize`, and `threads` throw `IllegalArgumentException` when the value is outside the accepted range. `shuffle` and `codec` throw `NullPointerException` when the argument is `null`.

### Shuffle values

| Value | Effect |
| --- | --- |
| `BloscShuffle.NONE` | Leave the bytes in input order. |
| `BloscShuffle.BYTE` | Byte-wise shuffle. Helps numeric arrays whose elements share high-order bytes. |
| `BloscShuffle.BIT` | Bit-wise shuffle. Often smaller than byte shuffle on low-entropy numeric data, and slower. |

### Codec values

| Value | Native name | Role |
| --- | --- | --- |
| `BloscCodec.BLOSCLZ` | `blosclz` | Blosc's own codec. Fast default. |
| `BloscCodec.LZ4` | `lz4` | Fast LZ4. |
| `BloscCodec.LZ4HC` | `lz4hc` | LZ4 high compression. Slower, usually smaller. |
| `BloscCodec.ZLIB` | `zlib` | Deflate via the bundled zlib. |
| `BloscCodec.ZSTD` | `zstd` | Zstandard inside the Blosc frame. |

## Decompression options

`Decompressor.with(BloscDecompressOptions.class)` returns a builder. The codec, shuffle, and type size are stored in the frame, so the decompressor only takes a thread count.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `threads(int)` | Worker threads inside one `decompress` call. The value must be `1` or greater. | `1` | no | yes |

A value below `1` throws `IllegalArgumentException`.

## Basic usage

This example compresses a little-endian `int` array with Zstandard, bit shuffle, and two threads, then restores it. `typeSize(4)` matches `Integer.BYTES`, which is what makes the shuffle useful.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.blosc.BloscCodec;
import io.nasumilu.compression.blosc.BloscDecompressOptions;
import io.nasumilu.compression.blosc.BloscOptions;

import java.nio.ByteBuffer;

public final class BloscExample {
    public static byte[] compressInts(int[] values) {
        ByteBuffer raw = ByteBuffer.allocate(values.length * Integer.BYTES);
        for (int value : values) {
            raw.putInt(value);
        }
        try (Compressor compressor = Compressor.with(BloscOptions.class)
                .codec(BloscCodec.ZSTD)
                .level(6)
                .bitShuffle()
                .typeSize(Integer.BYTES)
                .threads(2)
                .build()) {
            return compressor.compress(raw.array());
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(BloscDecompressOptions.class)
                .threads(2)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

Omitting every setter is valid. That compressor uses level `5`, byte shuffle, type size `1`, the BloscLZ codec, an automatic block size, and one thread:

```java
try (Compressor compressor = Compressor.with(BloscOptions.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
