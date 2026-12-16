/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc;

import io.nasumilu.compression.blosc.ffm.blosc_h;

/**
 * Pre-compression shuffle filter applied to each C-Blosc block before the internal codec.
 *
 * <p>Shuffling transposes bytes or bits across adjacent elements of width {@code typeSize}
 * so that corresponding high-order and low-order lanes are grouped contiguously. The
 * selected filter is stored in the compressed frame and reversed automatically on
 * decompression. Select a filter through {@link BloscOptions#shuffle(BloscShuffle)}
 * or the {@link BloscOptions#noShuffle()}, {@link BloscOptions#byteShuffle()}, and
 * {@link BloscOptions#bitShuffle()} shortcuts. The default is {@link #BYTE}.
 *
 * <p>C-Blosc applies the filter only when {@code typeSize} is from {@code 2} through
 * {@code 255}. Outside that range the library leaves the block unshuffled.
 */
public enum BloscShuffle {
    /**
     * Leaves each block unchanged before entropy coding ({@code BLOSC_NOSHUFFLE}).
     *
     * <p>Use this for unstructured payloads such as UTF-8 text, JSON, or already-compressed
     * binary blobs where byte-lane alignment provides no benefit.
     */
    NONE(blosc_h.BLOSC_NOSHUFFLE()),

    /**
     * Groups corresponding byte positions across adjacent elements of {@code typeSize} bytes
     * ({@code BLOSC_SHUFFLE}).
     *
     * <p>This is the default for general multi-byte numeric arrays
     * ({@code int[]}, {@code float[]}, {@code double[]}, {@code long[]}).
     */
    BYTE(blosc_h.BLOSC_SHUFFLE()),

    /**
     * Transposes individual bit planes across adjacent elements of {@code typeSize} bytes
     * ({@code BLOSC_BITSHUFFLE}).
     *
     * <p>Often achieves higher compression ratios than {@link #BYTE} when values span a
     * narrow dynamic range (such as small integers, booleans, or quantized sensor readings),
     * particularly when paired with fast codecs like {@link BloscCodec#LZ4} or
     * {@link BloscCodec#BLOSCLZ}. Bit shuffling is slower than byte shuffling.
     */
    BIT(blosc_h.BLOSC_BITSHUFFLE());

    private final int nativeCode;

    BloscShuffle(int nativeCode) {
        this.nativeCode = nativeCode;
    }

    /**
     * Returns the C-Blosc filter code passed to the native compression context.
     *
     * @return {@code BLOSC_NOSHUFFLE}, {@code BLOSC_SHUFFLE}, or {@code BLOSC_BITSHUFFLE}
     */
    int nativeCode() {
        return nativeCode;
    }
}
