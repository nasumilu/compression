/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4;

/**
 * Maximum uncompressed block size stored in an LZ4 frame descriptor.
 *
 * <p>The value is the {@code LZ4F_blockSizeID_t} written by
 * {@link Lz4Options#build()}. A larger block can improve the compression ratio,
 * with diminishing returns, and both the compressor and the decompressor reserve
 * memory for one block of that size. {@link Lz4Options} defaults to
 * {@link #DEFAULT}. The frame records the chosen size, and a decompressor from
 * {@link Lz4DecompressOptions} reads it from the header.
 *
 * @see Lz4Options#blockSize(Lz4BlockSize)
 */
public enum Lz4BlockSize {
    /**
     * Frame default ({@code LZ4F_default}, native code {@code 0}).
     *
     * <p>{@code LZ4F} treats this the same as {@link #MAX_64KB}. The maximum
     * uncompressed block is 64 KB (65,536 bytes).
     */
    DEFAULT(0),

    /**
     * 64 KB block ({@code LZ4F_max64KB}, native code {@code 4}).
     *
     * <p>The maximum uncompressed block is 65,536 bytes.
     */
    MAX_64KB(4),

    /**
     * 256 KB block ({@code LZ4F_max256KB}, native code {@code 5}).
     *
     * <p>The maximum uncompressed block is 262,144 bytes.
     */
    MAX_256KB(5),

    /**
     * 1 MB block ({@code LZ4F_max1MB}, native code {@code 6}).
     *
     * <p>The maximum uncompressed block is 1,048,576 bytes.
     */
    MAX_1MB(6),

    /**
     * 4 MB block ({@code LZ4F_max4MB}, native code {@code 7}).
     *
     * <p>The maximum uncompressed block is 4,194,304 bytes. This is the largest
     * block size defined by the LZ4 frame format.
     */
    MAX_4MB(7);

    private final int nativeCode;

    Lz4BlockSize(int nativeCode) {
        this.nativeCode = nativeCode;
    }

    /**
     * Returns the {@code LZ4F_blockSizeID_t} value written into the frame.
     *
     * @return the bundled encoder's block-size constant for this value
     */
    int nativeCode() {
        return nativeCode;
    }
}
