/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zlib;

import java.util.zip.Deflater;

/**
 * Deflate strategy for {@link ZlibOptions}.
 *
 * <p>Each constant maps to a {@link Deflater} strategy.
 * {@link ZlibOptions#strategy(ZlibStrategy)} stores the chosen constant, and
 * {@link ZlibOptions#build()} passes it to {@link Deflater#setStrategy(int)}.
 * The default builder value is {@link #DEFAULT}. The strategy is a compression
 * setting. A {@link ZlibDecompressOptions} decompressor reads the blocks from the
 * stream and has no strategy setter.
 *
 * @see ZlibOptions#strategy(ZlibStrategy)
 */
public enum ZlibStrategy {
    /**
     * {@link Deflater#DEFAULT_STRATEGY}. Balances LZ77 string matching and Huffman
     * coding. This is the {@link ZlibOptions} default.
     */
    DEFAULT(Deflater.DEFAULT_STRATEGY),

    /**
     * {@link Deflater#FILTERED}. Favors Huffman coding over long string matches.
     * It suits values a predictor has already made small, such as PNG scanline
     * filters.
     */
    FILTERED(Deflater.FILTERED),

    /**
     * {@link Deflater#HUFFMAN_ONLY}. Encodes literals with Huffman coding and does
     * no LZ77 string matching.
     */
    HUFFMAN_ONLY(Deflater.HUFFMAN_ONLY);

    private final int nativeCode;

    ZlibStrategy(int nativeCode) {
        this.nativeCode = nativeCode;
    }

    int nativeCode() {
        return nativeCode;
    }
}
