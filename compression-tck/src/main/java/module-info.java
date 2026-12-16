/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import org.jspecify.annotations.NullMarked;

/**
 * Technology compatibility kit for {@code nasumilu.compression} engines.
 *
 * <p>A codec test extends {@link io.nasumilu.compression.tck.AbstractCompressionContractTest}
 * and supplies one {@link io.nasumilu.compression.Compressor} and one
 * {@link io.nasumilu.compression.Decompressor}. JUnit Jupiter runs the inherited
 * tests on each concrete subclass. Every test obtains a fresh pair from those
 * two methods, closes both with try-with-resources, and checks one input shape
 * of {@link io.nasumilu.compression.Compressor} and
 * {@link io.nasumilu.compression.Decompressor}:
 * <ul>
 *   <li>{@code roundTripByteArray} compresses a {@code byte[]} and requires the
 *       compressed array to be non-empty and shorter than the payload.</li>
 *   <li>{@code roundTripDirectByteBuffer} compresses a direct
 *       {@link java.nio.ByteBuffer}. After {@code compress}, the input buffer's
 *       position equals its limit.</li>
 *   <li>{@code roundTripHeapByteBuffer} compresses a heap
 *       {@link java.nio.ByteBuffer} and checks the same position update.</li>
 *   <li>{@code roundTripOffHeapMemorySegment} compresses an off-heap
 *       {@link java.lang.foreign.MemorySegment} allocated in a confined
 *       {@link java.lang.foreign.Arena}. The compressed segment must be non-empty
 *       and shorter than the source segment.</li>
 *   <li>{@code roundTripFilePaths} compresses {@link java.nio.file.Path} files in
 *       a JUnit temporary directory ({@code input.bin} to {@code compressed.bin}
 *       to {@code restored.bin}). The compressed file must be shorter than the
 *       source file.</li>
 * </ul>
 * In every case the restored bytes equal the original payload.
 *
 * <p>Basic usage, with the codec's own options types in place of the names below:
 * <pre>{@code
 * class CodecCompressionTest extends AbstractCompressionContractTest {
 *
 *     @Override
 *     protected Compressor createCompressor() {
 *         return Compressor.with(CodecOptions.class)
 *                 .build();
 *     }
 *
 *     @Override
 *     protected Decompressor createDecompressor() {
 *         return Decompressor.with(CodecDecompressOptions.class).build();
 *     }
 * }
 * }</pre>
 *
 * <p>{@link io.nasumilu.compression.Compressor#with(Class) Compressor.with(Class)}
 * returns the codec's options builder, and {@code build()} creates the engine.
 * {@link io.nasumilu.compression.Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(Class, Consumer)} applies a customizer and builds in one call.
 * {@link io.nasumilu.compression.Decompressor#with(Class) Decompressor.with(Class)}
 * returns the decompression builder. The test run must resolve the codec module
 * that provides those options classes. A missing provider throws
 * {@link IllegalArgumentException} from {@code Compressor.with} or
 * {@code Decompressor.with}.
 *
 * <p>A modular test resolves this module and the codec under test:
 * <pre>{@code
 * module com.example.codec.test {
 *     requires nasumilu.compression.tck;
 *     requires nasumilu.example.compression;
 * }
 * }</pre>
 *
 * <p>{@code @}{@link org.jspecify.annotations.NullMarked NullMarked} applies to every
 * package in this module, so reference types in the exported API are non-null unless a
 * member says otherwise. This module requires {@code org.jspecify} for that annotation
 * and {@code java.logging} for the per-test log handler. It requires
 * {@code nasumilu.compression} and {@code org.junit.jupiter.api} transitively, so a
 * module that requires {@code nasumilu.compression.tck} also reads
 * {@link io.nasumilu.compression.Compressor},
 * {@link io.nasumilu.compression.Decompressor}, and the JUnit Jupiter API.
 *
 * <p>The exported package {@code io.nasumilu.compression.tck} contains one type,
 * {@link io.nasumilu.compression.tck.AbstractCompressionContractTest}. Subclasses
 * implement {@code createCompressor()} and {@code createDecompressor()}.
 * {@code samplePayload()} returns 65,536 bytes: 16,384 big-endian {@code int}
 * values from a {@link java.util.Random} seeded with {@code 42}. The walk starts
 * at {@code 100000}, and each step adds a delta from {@code -16} through {@code 16}.
 * A subclass may override that method. The byte-array and memory-segment tests
 * require the compressed form to be non-empty and shorter than the array it
 * returns, and the file test requires the compressed file to be shorter than
 * the source file.
 *
 * <p>Before each test the suite sets the {@code io.nasumilu.compression} logger to
 * {@link java.util.logging.Level#ALL} and adds a handler that records every
 * {@link java.util.logging.LogRecord} published on that logger. After the test
 * the suite removes the handler and restores the previous level. Codec loggers
 * named under {@code io.nasumilu.compression} publish to this logger through the
 * default parent handlers.
 *
 * <p>The artifact is {@code io.nasumilu:compression-tck:1.0.0}. The parent build
 * supplies it to codec modules with Maven test scope.
 */
@NullMarked
module nasumilu.compression.tck {
    requires transitive nasumilu.compression;
    requires transitive org.junit.jupiter.api;
    requires org.jspecify;
    requires java.logging;

    exports io.nasumilu.compression.tck;
}
