/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.blosc2.internal.Blosc2Compressor;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.SequenceLayout;
import java.lang.foreign.StructLayout;
import java.lang.foreign.ValueLayout;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Fluent builder for configuring and constructing a C-Blosc2 {@link Compressor}.
 *
 * <p>C-Blosc2 partitions input buffers into cache-friendly blocks, optionally applies a pre-compression
 * shuffle filter aligned to the element stride ({@code typeSize}), and compresses each block using
 * the selected internal codec across one or more worker threads.
 *
 * <p>Example usage via the compression SPI:
 * <pre>{@code
 * StructLayout point3D = MemoryLayout.structLayout(
 *         ValueLayout.JAVA_FLOAT.withName("x"),
 *         ValueLayout.JAVA_FLOAT.withName("y"),
 *         ValueLayout.JAVA_FLOAT.withName("z")
 * );
 *
 * try (Compressor blosc2 = Compressor.with(Blosc2Options.class, opt -> opt
 *         .forLayout(point3D)
 *         .useZstd()
 *         .byteShuffle()
 *         .level(6)
 *         .threads(4))) {
 *     MemorySegment compressed = blosc2.compress(pointsSegment, arena);
 * }
 * }</pre>
 *
 * <p>Default settings:
 * <ul>
 *   <li>Compression level: {@code 5}</li>
 *   <li>Shuffle filter: {@link Blosc2Shuffle#BYTE}</li>
 *   <li>Type size: {@code 1} byte</li>
 *   <li>Internal codec: {@link Blosc2Codec#BLOSCLZ}</li>
 *   <li>Block size: {@code 0} (automatic)</li>
 *   <li>Worker threads: {@code 1}</li>
 * </ul>
 */
public final class Blosc2Options implements CompressionOptions {

    private static final Logger log = Logger.getLogger(Blosc2Options.class.getName());

    private int level = 5;
    private Blosc2Shuffle shuffle = Blosc2Shuffle.BYTE;
    private int typeSize = 1;
    private Blosc2Codec codec = Blosc2Codec.BLOSCLZ;
    private int blockSize = 0; // 0 = automatic block size
    private int threads = 1;

    /**
     * Creates a new {@code Blosc2Options} builder initialized with default settings.
     */
    public Blosc2Options() {
    }

    /**
     * Sets the compression level balancing compression speed against output size.
     *
     * <p>Level {@code 0} stores data uncompressed within a Blosc2 frame, {@code 1} provides
     * the fastest compression, and {@code 9} maximizes compression ratio at higher CPU cost.
     *
     * @param level compression level from {@code 0} to {@code 9}
     * @return this builder instance
     * @throws IllegalArgumentException if {@code level} is outside the range {@code 0..9}
     */
    public Blosc2Options level(int level) {
        if (level < 0 || level > 9) {
            throw new IllegalArgumentException("Blosc2 compression level must be between 0 and 9: " + level);
        }
        this.level = level;
        return this;
    }

    /**
     * Sets the pre-compression shuffle filter applied to each block prior to entropy coding.
     *
     * <p>Shuffling transposes bytes or bits across adjacent elements of width {@code typeSize}
     * so that corresponding high-order and low-order bytes are grouped contiguously, greatly
     * improving compression ratios on structured numeric arrays.
     *
     * @param shuffle the shuffle filter strategy to apply
     * @return this builder instance
     * @throws NullPointerException if {@code shuffle} is {@code null}
     */
    public Blosc2Options shuffle(Blosc2Shuffle shuffle) {
        this.shuffle = Objects.requireNonNull(shuffle, "shuffle must not be null");
        return this;
    }

    /**
     * Disables shuffling prior to compression ({@link Blosc2Shuffle#NONE}).
     *
     * <p>Recommended for unstructured payloads such as UTF-8 text, JSON, or already-compressed
     * binary blobs where byte-lane alignment provides no benefit.
     *
     * @return this builder instance
     */
    public Blosc2Options noShuffle() {
        return shuffle(Blosc2Shuffle.NONE);
    }

    /**
     * Enables byte-wise shuffling prior to compression ({@link Blosc2Shuffle#BYTE}).
     *
     * <p>Groups corresponding byte positions across adjacent elements of {@code typeSize} bytes.
     * This is the recommended default for general multi-byte numeric arrays ({@code int[]},
     * {@code float[]}, {@code double[]}, {@code long[]}).
     *
     * @return this builder instance
     */
    public Blosc2Options byteShuffle() {
        return shuffle(Blosc2Shuffle.BYTE);
    }

    /**
     * Enables bit-wise shuffling prior to compression ({@link Blosc2Shuffle#BIT}).
     *
     * <p>Transposes individual bit planes across adjacent elements of {@code typeSize} bytes.
     * Often achieves higher compression ratios than {@link #byteShuffle()} when values span a
     * narrow dynamic range (such as small integers, booleans, or quantized sensor readings),
     * particularly when paired with fast codecs like {@link Blosc2Codec#LZ4} or {@link Blosc2Codec#BLOSCLZ}.
     *
     * @return this builder instance
     */
    public Blosc2Options bitShuffle() {
        return shuffle(Blosc2Shuffle.BIT);
    }

    /**
     * Sets the element stride in bytes used by the shuffle filter.
     *
     * <p>For optimal compression, {@code typeSize} should match the byte size of each individual
     * record or primitive element in the input buffer (for example, {@code 4} for 32-bit integers
     * or floats, or {@code 8} for 64-bit longs or doubles). Unlike C-Blosc v1, C-Blosc2 supports
     * arbitrary positive element widths beyond {@code 255} bytes.
     *
     * @param typeSize element size in bytes ({@code >= 1})
     * @return this builder instance
     * @throws IllegalArgumentException if {@code typeSize} is less than or equal to {@code 0}
     */
    public Blosc2Options typeSize(int typeSize) {
        if (typeSize <= 0) {
            throw new IllegalArgumentException("Blosc2 typeSize must be > 0: " + typeSize);
        }
        this.typeSize = typeSize;
        return this;
    }

    /**
     * Configures the element stride to {@code 1} byte ({@link Byte#BYTES}) for raw {@code byte[]} buffers.
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public Blosc2Options forBytes() {
        return typeSize(Byte.BYTES);
    }

    /**
     * Configures the element stride to {@code 1} byte and disables shuffling ({@link #noShuffle()})
     * for unstructured UTF-8/ASCII text, JSON, or log payloads.
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public Blosc2Options forText() {
        return typeSize(Byte.BYTES).noShuffle();
    }

    /**
     * Configures the element stride to {@code 2} bytes ({@link Short#BYTES}) for 16-bit elements
     * such as {@code short[]}, {@code char[]}, or IEEE 754 {@code float16} arrays.
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public Blosc2Options forShorts() {
        return typeSize(Short.BYTES);
    }

    /**
     * Configures the element stride to {@code 4} bytes ({@link Integer#BYTES}) for 32-bit integer
     * arrays ({@code int[]}) or packed 32-bit RGBA pixel buffers.
     *
     * @return this builder instance
     */
    public Blosc2Options forInts() {
        return typeSize(Integer.BYTES);
    }

    /**
     * Configures the element stride to {@code 4} bytes ({@link Float#BYTES}) for 32-bit IEEE 754
     * single-precision floating-point arrays ({@code float[]}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public Blosc2Options forFloats() {
        return typeSize(Float.BYTES);
    }

    /**
     * Configures the element stride to {@code 8} bytes ({@link Long#BYTES}) for 64-bit integer
     * arrays ({@code long[]}) or 64-bit epoch timestamps.
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public Blosc2Options forLongs() {
        return typeSize(Long.BYTES);
    }

    /**
     * Configures the element stride to {@code 8} bytes ({@link Double#BYTES}) for 64-bit IEEE 754
     * double-precision floating-point arrays ({@code double[]}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public Blosc2Options forDoubles() {
        return typeSize(Double.BYTES);
    }

    /**
     * Configures the element stride to {@code byteWidth} bytes for fixed-width binary records
     * or packed C structs (for example, {@code 12} for 3D {@code float} coordinates or {@code 16}
     * for 128-bit UUIDs).
     *
     * @param byteWidth fixed record size in bytes ({@code >= 1})
     * @return this builder instance
     * @throws IllegalArgumentException if {@code byteWidth} is less than or equal to {@code 0}
     */
    @SuppressWarnings("unused")
    public Blosc2Options forStruct(int byteWidth) {
        return typeSize(byteWidth);
    }

    /**
     * Configures the element stride and shuffle filter from a Foreign Function &amp; Memory
     * {@link MemoryLayout} (such as a {@link ValueLayout}, {@link StructLayout}, or
     * {@link SequenceLayout}), including any internal alignment padding defined by the layout.
     *
     * <p>If {@code layout} is a {@link SequenceLayout}, its immediate {@link SequenceLayout#elementLayout()
     * elementLayout()} is inspected. Single-byte value layouts enable bit-wise shuffling
     * ({@link #bitShuffle()}); all other layouts enable byte-wise shuffling ({@link #byteShuffle()}).
     *
     * @param layout the memory layout describing a single element, struct record, or sequence of elements
     * @return this builder instance
     * @throws NullPointerException     if {@code layout} is {@code null}
     * @throws ArithmeticException      if the resolved element byte size exceeds {@link Integer#MAX_VALUE}
     * @throws IllegalArgumentException if the resolved element byte size is {@code 0}
     */
    @SuppressWarnings("unused")
    public Blosc2Options forLayout(MemoryLayout layout) {
        Objects.requireNonNull(layout, "layout must not be null");

        MemoryLayout elementLayout = (layout instanceof SequenceLayout seq)
                ? seq.elementLayout()
                : layout;

        int size = Math.toIntExact(elementLayout.byteSize());
        if (size == 1 && elementLayout instanceof ValueLayout) {
            return typeSize(1).bitShuffle();
        }
        return typeSize(size).byteShuffle();
    }

    /**
     * Sets the underlying compression codec used to compress each shuffled block.
     *
     * @param codec the internal compression codec
     * @return this builder instance
     * @throws NullPointerException if {@code codec} is {@code null}
     */
    public Blosc2Options codec(Blosc2Codec codec) {
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        return this;
    }

    /**
     * Selects Zstandard ({@link Blosc2Codec#ZSTD}) as the internal compression codec,
     * offering high compression ratios with strong decompression throughput.
     *
     * @return this builder instance
     */
    public Blosc2Options useZstd() {
        return codec(Blosc2Codec.ZSTD);
    }

    /**
     * Selects LZ4 ({@link Blosc2Codec#LZ4}) as the internal compression codec,
     * prioritizing ultra-fast compression and decompression speeds.
     *
     * @return this builder instance
     */
    public Blosc2Options useLZ4() {
        return codec(Blosc2Codec.LZ4);
    }

    /**
     * Selects LZ4 High Compression ({@link Blosc2Codec#LZ4HC}) as the internal compression codec,
     * achieving higher compression ratios than standard LZ4 while preserving LZ4's fast decompression speed.
     *
     * @return this builder instance
     */
    public Blosc2Options useLZ4HC() {
        return codec(Blosc2Codec.LZ4HC);
    }

    /**
     * Selects Zlib ({@link Blosc2Codec#ZLIB}) as the internal compression codec.
     *
     * @return this builder instance
     */
    public Blosc2Options useZlib() {
        return codec(Blosc2Codec.ZLIB);
    }

    /**
     * Selects BloscLZ ({@link Blosc2Codec#BLOSCLZ}) as the internal compression codec,
     * Blosc's native cache-optimized LZ77 variant designed for low-latency in-memory workloads.
     *
     * @return this builder instance
     */
    public Blosc2Options useBloscLZ() {
        return codec(Blosc2Codec.BLOSCLZ);
    }

    /**
     * Sets the internal block size in bytes used to partition input buffers across CPU caches
     * and worker threads.
     *
     * @param blockSize block size in bytes, or {@code 0} to let C-Blosc2 automatically select
     *                  an optimal size based on compression level and codec
     * @return this builder instance
     * @throws IllegalArgumentException if {@code blockSize} is negative
     */
    @SuppressWarnings("unused")
    public Blosc2Options blockSize(int blockSize) {
        if (blockSize < 0) {
            throw new IllegalArgumentException("Blosc2 blockSize must be >= 0: " + blockSize);
        }
        this.blockSize = blockSize;
        return this;
    }

    /**
     * Sets the number of internal worker threads used to compress blocks in parallel.
     *
     * @param threads number of worker threads ({@code 1..32767})
     * @return this builder instance
     * @throws IllegalArgumentException if {@code threads} is outside the range {@code 1..32767}
     */
    public Blosc2Options threads(int threads) {
        if (threads <= 0 || threads > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Blosc2 threads must be between 1 and " + Short.MAX_VALUE + ": " + threads);
        }
        this.threads = threads;
        return this;
    }

    /**
     * Builds a configured C-Blosc2 {@link Compressor} backed by an off-heap {@code blosc2_context}.
     * <p>
     * Callers should close the returned compressor via {@code try-with-resources} when finished
     * to deterministically release native memory.
     *
     * @return a new {@link Compressor} configured with these options
     */
    @Override
    public Compressor build() {
        if (blockSize > 0) {
            if (blockSize < 128) {
                throw new IllegalArgumentException(
                        "blockSize must be 0 (auto) or >= 128 bytes: " + blockSize);
            }
            if (blockSize % typeSize != 0) {
                throw new IllegalArgumentException(
                        "blockSize (" + blockSize + ") must be a multiple of typeSize (" + typeSize + ")");
            }
        }

        Blosc2Shuffle effectiveShuffle;
        if (level == 0 || (typeSize == 1 && shuffle == Blosc2Shuffle.BYTE)) {
            effectiveShuffle = Blosc2Shuffle.NONE;
        } else {
            effectiveShuffle = shuffle;
        }

        log.info(() -> String.format(
                "Building Blosc2Compressor with effective settings: codec=%s, level=%d, shuffle=%s, typeSize=%d, blockSize=%s, threads=%d",
                codec,
                level,
                effectiveShuffle,
                typeSize,
                blockSize == 0 ? "auto" : blockSize + "B",
                threads));

        return new Blosc2Compressor(
                level, effectiveShuffle.nativeCode(), typeSize, codec.nativeCode(), blockSize, (short) threads);
    }
}
