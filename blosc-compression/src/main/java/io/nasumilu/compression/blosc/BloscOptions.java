/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.blosc.internal.BloscCompressor;

import java.lang.foreign.MemoryLayout;
import java.lang.foreign.SequenceLayout;
import java.lang.foreign.ValueLayout;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * Fluent builder for configuring and constructing a C-Blosc {@link Compressor}.
 *
 * <p>C-Blosc partitions input buffers into blocks, optionally applies a pre-compression
 * shuffle filter aligned to the element stride ({@code typeSize}), and compresses each
 * block with the selected internal codec across one or more worker threads. The frame
 * format is Blosc1.
 *
 * <p>Example usage via the compression SPI:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(BloscOptions.class)
 *         .useZstd()
 *         .bitShuffle()
 *         .typeSize(4)
 *         .level(6)
 *         .threads(4)
 *         .build()) {
 *     byte[] compressed = compressor.compress(data);
 * }
 * }</pre>
 *
 * <p>Default settings:
 * <ul>
 *   <li>Compression level: {@code 5}</li>
 *   <li>Shuffle filter: {@link BloscShuffle#BYTE}</li>
 *   <li>Type size: {@code 1} byte</li>
 *   <li>Internal codec: {@link BloscCodec#BLOSCLZ}</li>
 *   <li>Block size: {@code 0} (automatic)</li>
 *   <li>Worker threads: {@code 1}</li>
 * </ul>
 */
public final class BloscOptions implements CompressionOptions {

    private static final Logger log = Logger.getLogger(BloscOptions.class.getName());

    private int level = 5;
    private BloscShuffle shuffle = BloscShuffle.BYTE;
    private int typeSize = 1;
    private BloscCodec codec = BloscCodec.BLOSCLZ;
    private int blockSize = 0; // 0 = automatic block size
    private int threads = 1;

    /**
     * Creates a new {@code BloscOptions} builder initialized with default settings.
     */
    public BloscOptions() {
    }

    /**
     * Sets the compression level balancing compression speed against output size.
     *
     * <p>Level {@code 0} stores each block uncompressed inside a Blosc1 frame, {@code 1}
     * provides the fastest compression, and {@code 9} maximizes the compression ratio
     * at higher CPU cost.
     *
     * @param level compression level from {@code 0} to {@code 9}
     * @return this builder instance
     * @throws IllegalArgumentException if {@code level} is outside the range {@code 0..9}
     */
    public BloscOptions level(int level) {
        if (level < 0 || level > 9) {
            throw new IllegalArgumentException("Blosc compression level must be between 0 and 9: " + level);
        }
        this.level = level;
        return this;
    }

    /**
     * Sets the pre-compression shuffle filter applied to each block prior to entropy coding.
     *
     * <p>Shuffling transposes bytes or bits across adjacent elements of width {@code typeSize}
     * so that corresponding high-order and low-order bytes are grouped contiguously, which
     * improves compression ratios on structured numeric arrays. C-Blosc applies the filter
     * only when {@code typeSize} is from {@code 2} through {@code 255}.
     *
     * @param shuffle the shuffle filter strategy to apply
     * @return this builder instance
     * @throws NullPointerException if {@code shuffle} is {@code null}
     */
    public BloscOptions shuffle(BloscShuffle shuffle) {
        this.shuffle = Objects.requireNonNull(shuffle, "shuffle must not be null");
        return this;
    }

    /**
     * Disables shuffling prior to compression ({@link BloscShuffle#NONE}).
     *
     * <p>Use this for unstructured payloads such as UTF-8 text, JSON, or already-compressed
     * binary blobs where byte-lane alignment provides no benefit.
     *
     * @return this builder instance
     */
    public BloscOptions noShuffle() {
        return shuffle(BloscShuffle.NONE);
    }

    /**
     * Enables byte-wise shuffling prior to compression ({@link BloscShuffle#BYTE}).
     *
     * <p>Groups corresponding byte positions across adjacent elements of {@code typeSize} bytes.
     * This is the default for general multi-byte numeric arrays ({@code int[]}, {@code float[]},
     * {@code double[]}, {@code long[]}).
     *
     * @return this builder instance
     */
    public BloscOptions byteShuffle() {
        return shuffle(BloscShuffle.BYTE);
    }

    /**
     * Enables bit-wise shuffling prior to compression ({@link BloscShuffle#BIT}).
     *
     * <p>Transposes individual bit planes across adjacent elements of {@code typeSize} bytes.
     * Often achieves higher compression ratios than {@link #byteShuffle()} when values span a
     * narrow dynamic range (such as small integers, booleans, or quantized sensor readings),
     * particularly when paired with fast codecs like {@link BloscCodec#LZ4} or
     * {@link BloscCodec#BLOSCLZ}. Bit shuffling is slower than byte shuffling.
     *
     * @return this builder instance
     */
    public BloscOptions bitShuffle() {
        return shuffle(BloscShuffle.BIT);
    }

    /**
     * Sets the element stride in bytes used by the shuffle filter.
     *
     * <p>For useful shuffling, {@code typeSize} should match the byte size of each element
     * in the input (for example, {@code 4} for 32-bit integers or floats, or {@code 8} for
     * 64-bit longs or doubles). C-Blosc applies the shuffle filter only when {@code typeSize}
     * is from {@code 2} through {@code 255}. A {@code typeSize} of {@code 1} leaves the block
     * unshuffled.
     *
     * @param typeSize element size in bytes, from {@code 1} to {@code 255}
     * @return this builder instance
     * @throws IllegalArgumentException if {@code typeSize} is outside the range {@code 1..255}
     */
    public BloscOptions typeSize(int typeSize) {
        if (typeSize <= 0 || typeSize > 255) {
            throw new IllegalArgumentException("Blosc typeSize must be between 1 and 255: " + typeSize);
        }
        this.typeSize = typeSize;
        return this;
    }

    /**
     * Configures element size ({@code 1} byte) and {@link BloscShuffle#BIT} for 8-bit integer arrays ({@code byte}).
     *
     * <p>Byte shuffling a 1-byte element is a no-op, so this shortcut selects bit shuffle.
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forBytes() {
        return typeSize(Byte.BYTES).bitShuffle();
    }

    /**
     * Configures element size ({@code 2} bytes) and {@link BloscShuffle#BYTE} for 16-bit integer arrays ({@code short}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forShorts() {
        return typeSize(Short.BYTES).byteShuffle();
    }

    /**
     * Configures element size ({@code 2} bytes) and {@link BloscShuffle#BYTE} for 16-bit character arrays ({@code char}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forChars() {
        return typeSize(Character.BYTES).byteShuffle();
    }

    /**
     * Configures element size ({@code 4} bytes) and {@link BloscShuffle#BYTE} for 32-bit integer arrays ({@code int}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forInts() {
        return typeSize(Integer.BYTES).byteShuffle();
    }

    /**
     * Configures element size ({@code 8} bytes) and {@link BloscShuffle#BYTE} for 64-bit integer arrays ({@code long}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forLongs() {
        return typeSize(Long.BYTES).byteShuffle();
    }

    /**
     * Configures element size ({@code 4} bytes) and {@link BloscShuffle#BYTE} for 32-bit floating-point arrays ({@code float}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forFloats() {
        return typeSize(Float.BYTES).byteShuffle();
    }

    /**
     * Configures element size ({@code 8} bytes) and {@link BloscShuffle#BYTE} for 64-bit floating-point arrays ({@code double}).
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forDoubles() {
        return typeSize(Double.BYTES).byteShuffle();
    }

    /**
     * Configures element size ({@code 1} byte) and disables shuffling ({@link BloscShuffle#NONE})
     * for unstructured UTF-8 or ASCII text, JSON, or raw binary payloads.
     *
     * @return this builder instance
     */
    @SuppressWarnings("unused")
    public BloscOptions forText() {
        return typeSize(1).noShuffle();
    }

    /**
     * Configures the element stride and shuffle filter from a Foreign Function &amp; Memory
     * {@link MemoryLayout} (such as a {@link ValueLayout}, {@link java.lang.foreign.StructLayout}, or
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
    public BloscOptions forLayout(MemoryLayout layout) {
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
    public BloscOptions codec(BloscCodec codec) {
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        return this;
    }

    /**
     * Selects Zstandard ({@link BloscCodec#ZSTD}) as the internal compression codec,
     * offering high compression ratios with strong decompression throughput.
     *
     * @return this builder instance
     */
    public BloscOptions useZstd() {
        return codec(BloscCodec.ZSTD);
    }

    /**
     * Selects LZ4 ({@link BloscCodec#LZ4}) as the internal compression codec,
     * prioritizing ultra-fast compression and decompression speeds.
     *
     * @return this builder instance
     */
    public BloscOptions useLZ4() {
        return codec(BloscCodec.LZ4);
    }

    /**
     * Selects LZ4 High Compression ({@link BloscCodec#LZ4HC}) as the internal compression codec,
     * achieving higher compression ratios than standard LZ4 while preserving LZ4's fast decompression speed.
     *
     * @return this builder instance
     */
    public BloscOptions useLZ4HC() {
        return codec(BloscCodec.LZ4HC);
    }

    /**
     * Selects Zlib ({@link BloscCodec#ZLIB}) as the internal compression codec.
     *
     * @return this builder instance
     */
    public BloscOptions useZlib() {
        return codec(BloscCodec.ZLIB);
    }

    /**
     * Selects BloscLZ ({@link BloscCodec#BLOSCLZ}) as the internal compression codec,
     * Blosc's native cache-optimized LZ77 variant designed for low-latency in-memory workloads.
     *
     * @return this builder instance
     */
    public BloscOptions useBloscLZ() {
        return codec(BloscCodec.BLOSCLZ);
    }

    /**
     * Sets the internal block size in bytes used to partition input buffers across CPU caches
     * and worker threads.
     *
     * @param blockSize block size in bytes, or {@code 0} to let C-Blosc choose automatically
     * @return this builder instance
     * @throws IllegalArgumentException if {@code blockSize} is negative
     */
    public BloscOptions blockSize(int blockSize) {
        if (blockSize < 0) {
            throw new IllegalArgumentException("Blosc blockSize must be >= 0: " + blockSize);
        }
        this.blockSize = blockSize;
        return this;
    }

    /**
     * Sets the number of internal worker threads used to compress blocks in parallel.
     *
     * <p>C-Blosc rejects a count above {@code 256} ({@code BLOSC_MAX_THREADS}) when
     * compression runs.
     *
     * @param threads number of worker threads ({@code >= 1})
     * @return this builder instance
     * @throws IllegalArgumentException if {@code threads} is less than {@code 1}
     */
    public BloscOptions threads(int threads) {
        if (threads <= 0) {
            throw new IllegalArgumentException("Blosc threads must be >= 1: " + threads);
        }
        this.threads = threads;
        return this;
    }

    /**
     * Builds a configured C-Blosc {@link Compressor}.
     *
     * <p>Level, shuffle, type size, codec name, block size, and thread count are fixed on
     * the returned compressor and forwarded to {@code blosc_compress_ctx}. C-Blosc stores
     * the block unchanged when the level is {@code 0}, and byte shuffle is a no-op when
     * {@code typeSize} is {@code 1}. In those cases the compressor is built with
     * {@link BloscShuffle#NONE}. The effective settings are logged through
     * {@code java.util.logging} at {@code INFO}.
     *
     * @return a new {@link Compressor} configured with these options
     */
    @Override
    public Compressor build() {
        BloscShuffle effectiveShuffle;
        if (level == 0 || (typeSize == 1 && shuffle == BloscShuffle.BYTE)) {
            effectiveShuffle = BloscShuffle.NONE;
        } else {
            effectiveShuffle = shuffle;
        }

        log.info(() -> String.format(
                "Building BloscCompressor with effective settings: codec=%s, level=%d, shuffle=%s, typeSize=%d, blockSize=%s, threads=%d",
                codec,
                level,
                effectiveShuffle,
                typeSize,
                blockSize == 0 ? "auto" : blockSize + "B",
                threads));

        return new BloscCompressor(
                level, effectiveShuffle.nativeCode(), typeSize, codec.nativeName(), blockSize, threads);
    }
}
