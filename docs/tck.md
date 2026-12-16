# Contract tests

`io.nasumilu.compression.tck.AbstractCompressionContractTest` is a JUnit Jupiter suite for one `Compressor` and `Decompressor` pair. Artifact `io.nasumilu:compression-tck:1.0.0` is test scope. The parent build supplies it to the codec modules.

| | |
| --- | --- |
| Maven artifact | `io.nasumilu:compression-tck:1.0.0` |
| JPMS module | `nasumilu.compression.tck` |
| Package | `io.nasumilu.compression.tck` |

The module requires `nasumilu.compression` and `org.junit.jupiter.api` transitively, so a test module that requires `nasumilu.compression.tck` also reads `Compressor`, `Decompressor`, and the JUnit Jupiter API. It provides no compression service.

```xml
<dependency>
    <groupId>io.nasumilu</groupId>
    <artifactId>compression-tck</artifactId>
    <version>1.0.0</version>
    <scope>test</scope>
</dependency>
```

That dependency brings `junit-jupiter-api`. This build runs the suite with JUnit Jupiter 6.1.3. A modular test also requires the codec under test:

```java
module com.example.codec.test {
    requires nasumilu.compression.tck;
    requires nasumilu.zstd.compression;
}
```

Native codecs still need `--enable-native-access` for the codec module. A missing provider throws `IllegalArgumentException` from `Compressor.with` or `Decompressor.with`.

## What a subclass implements

Extend `AbstractCompressionContractTest` and implement `createCompressor()` and `createDecompressor()`. Jupiter runs the five inherited tests on that subclass. Each test calls both methods once, closes the engines with try-with-resources, and checks that decompression restores `samplePayload()`.

```java
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import io.nasumilu.compression.zstd.ZstdDecompressOptions;
import io.nasumilu.compression.zstd.ZstdOptions;

class ZstdContractTest extends AbstractCompressionContractTest {

    @Override
    protected Compressor createCompressor() {
        return Compressor.with(ZstdOptions.class)
                .level(6)
                .checksum(true)
                .build();
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(ZstdDecompressOptions.class).build();
    }
}
```

`Compressor.with(Class, Consumer)` applies a customizer and builds in one call:

```java
return Compressor.with(ZstdOptions.class, options -> options.level(6).checksum(true));
```

The bytes written by `createCompressor()` must be readable by `createDecompressor()`.

## Inherited tests

`samplePayload()` returns 65,536 bytes: 16,384 big-endian `int` values from `java.util.Random` seeded with `42`. The walk starts at `100000`. Each step adds `nextInt(33) - 16`, a delta from `-16` through `16`. A subclass may override that method. `roundTripByteArray` and `roundTripOffHeapMemorySegment` require the compressed form to be non-empty and shorter than the array that method returns. `roundTripFilePaths` requires the compressed file to be shorter than the file written from that array.

| Test | Input | Extra check |
| --- | --- | --- |
| `roundTripByteArray` | The payload as a `byte[]` | The compressed array is non-empty and shorter than the payload |
| `roundTripDirectByteBuffer` | A direct `ByteBuffer` filled with the payload | After `compress`, the input buffer's position equals its limit |
| `roundTripHeapByteBuffer` | A heap `ByteBuffer` that wraps the payload | After `compress`, the input buffer's position equals its limit |
| `roundTripOffHeapMemorySegment` | An off-heap copy in `Arena.ofConfined()` | The compressed segment is non-empty and shorter than the source segment |
| `roundTripFilePaths` | `input.bin` in a JUnit temporary directory | `compressed.bin` is shorter than `input.bin`. The restored file is `restored.bin` |

In every test the restored bytes equal the original payload. The direct-buffer and heap-buffer tests do not compare compressed sizes.

## Log capture

Before each test the suite sets the `io.nasumilu.compression` logger to `Level.ALL` and adds a handler that stores every `LogRecord` published on that logger. After the test the suite removes the handler and restores the previous level. Codec loggers named under `io.nasumilu.compression` publish to this logger through the default parent handlers. The stored records stay inside the suite. The inherited tests assert the round trip. They do not assert log lines.
