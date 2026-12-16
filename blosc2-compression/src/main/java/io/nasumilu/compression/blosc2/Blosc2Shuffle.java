/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2;

import io.nasumilu.compression.blosc2.ffm.blosc2_h;

/**
 * Pre-compression shuffle filter applied to each C-Blosc2 block before the internal codec.
 *
 * <p>Shuffling transposes bytes or bits across adjacent elements of width {@code typeSize}
 * so that corresponding high-order and low-order lanes are grouped contiguously. The
 * selected filter is stored in the compressed frame and reversed automatically on
 * decompression. Select a filter through {@link Blosc2Options#shuffle(Blosc2Shuffle)}
 * or the {@link Blosc2Options#noShuffle()}, {@link Blosc2Options#byteShuffle()}, and
 * {@link Blosc2Options#bitShuffle()} shortcuts.
 *
 * <p>When the compression level is {@code 0}, or when byte shuffling is requested with a
 * {@code typeSize} of {@code 1}, {@link Blosc2Options#build()} substitutes {@link #NONE}.
 */
public enum Blosc2Shuffle {
    /**
     * Leaves each block unchanged before entropy coding ({@code BLOSC_NOSHUFFLE}).
     *
     * <p>Recommended for unstructured payloads such as UTF-8 text, JSON, or already-compressed
     * binary blobs where byte-lane alignment provides no benefit.
     */
    NONE((byte) blosc2_h.BLOSC_NOSHUFFLE()),

    /**
     * Groups corresponding byte positions across adjacent elements of {@code typeSize} bytes
     * ({@code BLOSC_SHUFFLE}).
     *
     * <p>This is the recommended default for general multi-byte numeric arrays
     * ({@code int[]}, {@code float[]}, {@code double[]}, {@code long[]}).
     */
    BYTE((byte) blosc2_h.BLOSC_SHUFFLE()),

    /**
     * Transposes individual bit planes across adjacent elements of {@code typeSize} bytes
     * ({@code BLOSC_BITSHUFFLE}).
     *
     * <p>Often achieves higher compression ratios than {@link #BYTE} when values span a
     * narrow dynamic range (such as small integers, booleans, or quantized sensor readings),
     * particularly when paired with fast codecs like {@link Blosc2Codec#LZ4} or
     * {@link Blosc2Codec#BLOSCLZ}. Bit shuffling is slower than byte shuffling.
     */
    BIT((byte) blosc2_h.BLOSC_BITSHUFFLE());

    private final byte nativeCode;

    Blosc2Shuffle(byte nativeCode) {
        this.nativeCode = nativeCode;
    }

    /**
     * Returns the C-Blosc2 filter code passed to the native compression context.
     *
     * @return {@code BLOSC_NOSHUFFLE}, {@code BLOSC_SHUFFLE}, or {@code BLOSC_BITSHUFFLE}
     */
    byte nativeCode() {
        return nativeCode;
    }
}

