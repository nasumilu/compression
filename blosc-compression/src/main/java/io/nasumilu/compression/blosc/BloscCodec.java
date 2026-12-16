/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc;

/**
 * Internal codec C-Blosc uses to compress each shuffled block.
 *
 * <p>The codec is stored in the compressed frame and selected automatically on
 * decompression. Choose one through {@link BloscOptions#codec(BloscCodec)} or the
 * {@link BloscOptions#useBloscLZ()}, {@link BloscOptions#useLZ4()},
 * {@link BloscOptions#useLZ4HC()}, {@link BloscOptions#useZlib()}, and
 * {@link BloscOptions#useZstd()} shortcuts. The default is {@link #BLOSCLZ}.
 * The bundled library is built with all five codecs.
 */
public enum BloscCodec {
    /**
     * Blosc's native cache-optimized LZ77 variant, designed for low-latency in-memory
     * workloads ({@code "blosclz"}).
     *
     * <p>This is the default codec.
     */
    BLOSCLZ("blosclz"),

    /**
     * LZ4, prioritizing ultra-fast compression and decompression ({@code "lz4"}).
     */
    LZ4("lz4"),

    /**
     * LZ4 High Compression, achieving higher compression ratios than {@link #LZ4} while
     * preserving LZ4's fast decompression speed ({@code "lz4hc"}).
     *
     * <p>LZ4HC and LZ4 share the same compressed format.
     */
    LZ4HC("lz4hc"),

    /**
     * Zlib (DEFLATE), using the zlib bundled with C-Blosc ({@code "zlib"}).
     */
    ZLIB("zlib"),

    /**
     * Zstandard, offering high compression ratios with strong decompression throughput
     * ({@code "zstd"}).
     */
    ZSTD("zstd");

    private final String nativeName;

    BloscCodec(String nativeName) {
        this.nativeName = nativeName;
    }

    /**
     * Returns the C-Blosc compressor name passed to {@code blosc_compress_ctx}.
     *
     * @return {@code "blosclz"}, {@code "lz4"}, {@code "lz4hc"}, {@code "zlib"}, or {@code "zstd"}
     */
    public String nativeName() {
        return nativeName;
    }
}