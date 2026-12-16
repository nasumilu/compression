/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
import io.nasumilu.compression.blosc2.internal.Blosc2CompressionProvider;
import io.nasumilu.compression.blosc2.internal.Blosc2DecompressionProvider;
import io.nasumilu.compression.spi.CompressionProvider;
import io.nasumilu.compression.spi.DecompressionProvider;
import org.jspecify.annotations.NullMarked;

/**
 * JPMS binding for C-Blosc2 3.9.2.
 *
 * <p>This module compresses and decompresses a single Blosc2 frame. C-Blosc2 splits the input
 * into blocks, applies an optional shuffle filter aligned to the element stride, and compresses
 * each block with an internal codec across one or more worker threads. The codec, shuffle, and
 * element stride are stored in the frame and read back during decompression.
 *
 * <p>Application code enters through the compression SPI in {@code nasumilu.compression}:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(Blosc2Options.class)
 *         .useZstd()
 *         .byteShuffle()
 *         .level(6)
 *         .threads(4)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(Blosc2DecompressOptions.class)
 *         .threads(4)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>A modular application resolves the service providers by requiring this module:
 * <pre>{@code
 * module com.example.app {
 *     requires nasumilu.compression;
 *     requires nasumilu.blosc2.compression;
 * }
 * }</pre>
 *
 * <p>The exported package {@code io.nasumilu.compression.blosc2} contains the configuration API:
 * <ul>
 *   <li>{@link io.nasumilu.compression.blosc2.Blosc2Options} configures compression.
 *       Defaults are level {@code 5}, {@link io.nasumilu.compression.blosc2.Blosc2Shuffle#BYTE},
 *       type size {@code 1}, {@link io.nasumilu.compression.blosc2.Blosc2Codec#BLOSCLZ},
 *       automatic block size, and one worker thread.</li>
 *   <li>{@link io.nasumilu.compression.blosc2.Blosc2DecompressOptions} configures decompression.
 *       The only setting is the worker-thread count, which defaults to {@code 1}.</li>
 *   <li>{@link io.nasumilu.compression.blosc2.Blosc2Codec} selects the block codec.</li>
 *   <li>{@link io.nasumilu.compression.blosc2.Blosc2Shuffle} selects the pre-compression filter:
 *       none, byte-wise, or bit-wise.</li>
 * </ul>
 *
 * <p>The module provides {@link io.nasumilu.compression.spi.CompressionProvider} through
 * {@link io.nasumilu.compression.blosc2.internal.Blosc2CompressionProvider} and
 * {@link io.nasumilu.compression.spi.DecompressionProvider} through
 * {@link io.nasumilu.compression.blosc2.internal.Blosc2DecompressionProvider}.
 * {@code Compressor.with} and {@code Decompressor.with} look those providers up.
 * The provider classes, the compressor and decompressor implementations, and the generated
 * FFM bindings stay inside this module.
 *
 * <p>{@code build()} logs the effective settings through {@code java.util.logging} at
 * {@code INFO}. Callers close the returned {@link io.nasumilu.compression.Compressor} or
 * {@link io.nasumilu.compression.Decompressor} with try-with-resources so the off-heap
 * {@code blosc2_context} is released.
 *
 * <p>The native library {@code blosc2} for Linux, macOS, and Windows ({@code x86_64} and
 * {@code aarch64}) is packed in this module and loaded on first use. Launch the JVM with
 * {@code --enable-native-access=nasumilu.blosc2.compression}. A single input larger than
 * {@code Integer.MAX_VALUE - 32} bytes is rejected. The shipped library is built with BloscLZ,
 * LZ4, LZ4HC, and Zstandard. {@link io.nasumilu.compression.blosc2.Blosc2Codec#ZLIB} is accepted
 * by the builder, and compression with that codec fails when {@code compress} runs because zlib
 * is not linked into the library.
 */
@NullMarked
module nasumilu.blosc2.compression {

    requires org.jspecify;

    requires transitive nasumilu.compression;
    requires java.logging;

    exports io.nasumilu.compression.blosc2;

    provides CompressionProvider with Blosc2CompressionProvider;
    provides DecompressionProvider with Blosc2DecompressionProvider;

}