# Blosc2

[C-Blosc2](https://github.com/Blosc/c-blosc2) 3.9.2, exposed as `io.nasumilu.compression.blosc2.Blosc2Options` and `Blosc2DecompressOptions`.

Blosc2 is the successor of Blosc1. It still splits the input into blocks, applies a shuffle filter, and compresses each block. The frame format is Blosc2, so a Blosc1 decompressor cannot read it. A single input larger than `Integer.MAX_VALUE - 32` bytes is rejected.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:blosc2-compression:3.9.2` |
| JPMS module | `nasumilu.blosc2.compression` |
| Native access | `--enable-native-access=nasumilu.blosc2.compression` |
| Package | `io.nasumilu.compression.blosc2` |

```java
module com.example.app {
    requires nasumilu.compression;
    requires nasumilu.blosc2.compression;
}
```

## Compression options

`Compressor.with(Blosc2Options.class)` returns a builder. Every option has a default, so none of them are required. `build()` creates a native compression context. `close()` frees that context.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `level(int)` | Compression effort for the selected codec. Accepted values are `0` through `9`. `0` stores the block without compressing it. `9` is the strongest setting. | `5` | no | yes |
| `shuffle(Blosc2Shuffle)` | Filter applied before the codec. `noShuffle()`, `byteShuffle()`, and `bitShuffle()` set `NONE`, `BYTE`, and `BIT`. Byte shuffle groups bytes of the same significance. Bit shuffle does the same at bit granularity. Shuffle runs only when `typeSize` is from `2` through `255`. | `Blosc2Shuffle.BYTE` | no | yes |
| `typeSize(int)` | Width, in bytes, of one element in the input. The value must be greater than `0`. Use `4` for `int` and `float`, `8` for `long` and `double`. The shuffle filter uses this width. | `1` | no | yes |
| `codec(Blosc2Codec)` | Codec that compresses each block. `useBloscLZ()`, `useLZ4()`, `useLZ4HC()`, `useZlib()`, and `useZstd()` select `BLOSCLZ`, `LZ4`, `LZ4HC`, `ZLIB`, and `ZSTD`. | `Blosc2Codec.BLOSCLZ` | no | yes |
| `blockSize(int)` | Requested block size in bytes. `0` lets Blosc2 pick a size. Any negative value is rejected. | `0` | no | yes |
| `threads(int)` | Worker threads for the compression context. Accepted values are `1` through `32767` (`Short.MAX_VALUE`). | `1` | no | yes |

`level`, `typeSize`, `blockSize`, and `threads` throw `IllegalArgumentException` when the value is outside the accepted range. `shuffle` and `codec` throw `NullPointerException` when the argument is `null`.

### Shuffle values

| Value | Effect |
| --- | --- |
| `Blosc2Shuffle.NONE` | Leave the bytes in input order. |
| `Blosc2Shuffle.BYTE` | Byte-wise shuffle. Helps numeric arrays whose elements share high-order bytes. |
| `Blosc2Shuffle.BIT` | Bit-wise shuffle. Often smaller than byte shuffle on low-entropy numeric data, and slower. |

### Codec values

| Value | Bundled | Role |
| --- | --- | --- |
| `Blosc2Codec.BLOSCLZ` | yes | BloscLZ, compiled into C-Blosc2. |
| `Blosc2Codec.LZ4` | yes | Fast LZ4. |
| `Blosc2Codec.LZ4HC` | yes | LZ4 high compression. Slower, usually smaller. |
| `Blosc2Codec.ZSTD` | yes | Zstandard inside the Blosc2 frame. |
| `Blosc2Codec.ZLIB` | no | Present on the enum and accepted by `codec()` and `useZlib()`. The library shipped with this module is built without zlib, so compression with `ZLIB` fails when `compress` runs. |

## Decompression options

`Decompressor.with(Blosc2DecompressOptions.class)` returns a builder. The codec, shuffle, and type size are stored in the frame.

| Option | Description | Default | Required | Optional |
| --- | --- | --- | --- | --- |
| `threads(int)` | Worker threads for the decompression context. Accepted values are `1` through `32767`. | `1` | no | yes |

A value outside that range throws `IllegalArgumentException`. `close()` frees the native context. A call after `close()` throws `IllegalStateException`.

## Basic usage

This example compresses a little-endian `int` array with LZ4, bit shuffle, and two threads, then restores it.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.blosc2.Blosc2DecompressOptions;
import io.nasumilu.compression.blosc2.Blosc2Options;

import java.nio.ByteBuffer;

public final class Blosc2Example {
    public static byte[] compressInts(int[] values) {
        ByteBuffer raw = ByteBuffer.allocate(values.length * Integer.BYTES);
        for (int value : values) {
            raw.putInt(value);
        }
        try (Compressor compressor = Compressor.with(Blosc2Options.class)
                .useLZ4()
                .level(5)
                .bitShuffle()
                .typeSize(Integer.BYTES)
                .threads(2)
                .build()) {
            return compressor.compress(raw.array());
        }
    }

    public static byte[] decompress(byte[] compressed) {
        try (Decompressor decompressor = Decompressor.with(Blosc2DecompressOptions.class)
                .threads(2)
                .build()) {
            return decompressor.decompress(compressed);
        }
    }
}
```

The default compressor is level `5`, byte shuffle, type size `1`, BloscLZ, an automatic block size, and one thread:

```java
try (Compressor compressor = Compressor.with(Blosc2Options.class).build()) {
    byte[] compressed = compressor.compress(raw);
}
```

File paths use the same builders. `compress(Path, Path)` and `decompress(Path, Path)` throw `IOException`.

```java
compressor.compress(sourceFile, compressedFile);
decompressor.decompress(compressedFile, restoredFile);
```
