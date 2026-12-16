/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import io.nasumilu.compression.blosc.internal.BloscCompressionProvider;
import io.nasumilu.compression.blosc.internal.BloscDecompressionProvider;
import org.jspecify.annotations.NullMarked;
import io.nasumilu.compression.spi.CompressionProvider;
import io.nasumilu.compression.spi.DecompressionProvider;

/**
 * JPMS binding for C-Blosc 1.21.7.
 *
 * <p>This module compresses and decompresses a single Blosc1 frame. C-Blosc splits the input
 * into blocks, applies an optional shuffle filter aligned to the element stride, and compresses
 * each block with an internal codec across one or more worker threads. The codec, shuffle, and
 * element stride are stored in the frame and read back during decompression.
 *
 * <p>Application code enters through the compression SPI in {@code nasumilu.compression}:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(BloscOptions.class)
 *         .useZstd()
 *         .bitShuffle()
 *         .typeSize(4)
 *         .level(6)
 *         .threads(4)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(BloscDecompressOptions.class)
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
 *     requires nasumilu.blosc.compression;
 * }
 * }</pre>
 *
 * <p>The exported package {@code io.nasumilu.compression.blosc} contains the configuration API:
 * <ul>
 *   <li>{@link io.nasumilu.compression.blosc.BloscOptions} configures compression.
 *       Defaults are level {@code 5}, {@link io.nasumilu.compression.blosc.BloscShuffle#BYTE},
 *       type size {@code 1}, {@link io.nasumilu.compression.blosc.BloscCodec#BLOSCLZ},
 *       automatic block size, and one worker thread. Shuffle runs only when the type size is
 *       from {@code 2} through {@code 255}.</li>
 *   <li>{@link io.nasumilu.compression.blosc.BloscDecompressOptions} configures decompression.
 *       The only setting is the worker-thread count, which defaults to {@code 1}.</li>
 *   <li>{@link io.nasumilu.compression.blosc.BloscCodec} selects the block codec:
 *       BloscLZ, LZ4, LZ4HC, zlib, or Zstandard.</li>
 *   <li>{@link io.nasumilu.compression.blosc.BloscShuffle} selects the pre-compression filter:
 *       none, byte-wise, or bit-wise.</li>
 * </ul>
 *
 * <p>The module also exports {@code io.nasumilu.compression.blosc.internal}, which holds
 * {@link io.nasumilu.compression.blosc.internal.BloscCompressionProvider},
 * {@link io.nasumilu.compression.blosc.internal.BloscDecompressionProvider}, and the
 * compressor and decompressor implementations. It provides
 * {@link io.nasumilu.compression.spi.CompressionProvider} through
 * {@link io.nasumilu.compression.blosc.internal.BloscCompressionProvider} and
 * {@link io.nasumilu.compression.spi.DecompressionProvider} through
 * {@link io.nasumilu.compression.blosc.internal.BloscDecompressionProvider}.
 * {@code Compressor.with} and {@code Decompressor.with} look those providers up.
 * The generated FFM bindings in {@code io.nasumilu.compression.blosc.ffm} stay inside this module.
 *
 * <p>{@code BloscOptions.build()} logs the effective settings through {@code java.util.logging}
 * at {@code INFO}. Byte shuffle is logged and forwarded as {@code NONE} when the level is
 * {@code 0} or the type size is {@code 1}, which is what C-Blosc applies.
 *
 * <p>The native library {@code blosc} for Linux, macOS, and Windows ({@code x86_64} and
 * {@code aarch64}) is packed in this module and loaded on first use. Launch the JVM with
 * {@code --enable-native-access=nasumilu.blosc.compression}. A single input larger than
 * {@code Integer.MAX_VALUE - 16} bytes is rejected. C-Blosc rejects a worker-thread count
 * above {@code 256} ({@code BLOSC_MAX_THREADS}) when compression or decompression runs.
 * The shipped library is built with BloscLZ, LZ4, LZ4HC, zlib, and Zstandard.
 */
@NullMarked
module nasumilu.blosc.compression {
    requires org.jspecify;

    requires transitive nasumilu.compression;
    requires java.logging;

    exports io.nasumilu.compression.blosc;

    provides CompressionProvider with BloscCompressionProvider;

    provides DecompressionProvider with BloscDecompressionProvider;
}