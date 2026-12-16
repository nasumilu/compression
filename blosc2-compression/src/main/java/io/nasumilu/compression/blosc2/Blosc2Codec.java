/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2;

import io.nasumilu.compression.blosc2.ffm.blosc2_h;

/**
 * Internal codec C-Blosc2 uses to compress each shuffled block.
 *
 * <p>The codec is stored in the compressed frame and selected automatically on
 * decompression. Choose one through {@link Blosc2Options#codec(Blosc2Codec)} or the
 * {@link Blosc2Options#useBloscLZ()}, {@link Blosc2Options#useLZ4()},
 * {@link Blosc2Options#useLZ4HC()}, {@link Blosc2Options#useZlib()}, and
 * {@link Blosc2Options#useZstd()} shortcuts. The default is {@link #BLOSCLZ}.
 */
public enum Blosc2Codec {
    /**
     * Blosc's native cache-optimized LZ77 variant, designed for low-latency in-memory
     * workloads ({@code BLOSC_BLOSCLZ}).
     *
     * <p>This is the default codec.
     */
    BLOSCLZ((byte) blosc2_h.BLOSC_BLOSCLZ()),

    /**
     * LZ4, prioritizing ultra-fast compression and decompression ({@code BLOSC_LZ4}).
     */
    LZ4((byte) blosc2_h.BLOSC_LZ4()),

    /**
     * LZ4 High Compression, achieving higher compression ratios than {@link #LZ4} while
     * preserving LZ4's fast decompression speed ({@code BLOSC_LZ4HC}).
     *
     * <p>LZ4HC and LZ4 share the same compressed format.
     */
    LZ4HC((byte) blosc2_h.BLOSC_LZ4HC()),

    /**
     * Zlib (DEFLATE) ({@code BLOSC_ZLIB}).
     */
    ZLIB((byte) blosc2_h.BLOSC_ZLIB()),

    /**
     * Zstandard, offering high compression ratios with strong decompression throughput
     * ({@code BLOSC_ZSTD}).
     */
    ZSTD((byte) blosc2_h.BLOSC_ZSTD());

    private final byte nativeCode;

    Blosc2Codec(byte nativeCode) {
        this.nativeCode = nativeCode;
    }

    /**
     * Returns the C-Blosc2 codec code passed to the native compression context.
     *
     * @return {@code BLOSC_BLOSCLZ}, {@code BLOSC_LZ4}, {@code BLOSC_LZ4HC}, {@code BLOSC_ZLIB},
     *         or {@code BLOSC_ZSTD}
     */
    byte nativeCode() {
        return nativeCode;
    }
}
