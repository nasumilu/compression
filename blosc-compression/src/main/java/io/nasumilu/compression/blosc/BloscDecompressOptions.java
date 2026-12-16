/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.blosc.internal.BloscDecompressor;

/**
 * Fluent builder for configuring and constructing a C-Blosc {@link Decompressor}.
 *
 * <p>C-Blosc stores the codec, shuffle filter, and element stride in the compressed frame.
 * Decompression reads those from the frame header. The only setting configured here is the
 * number of worker threads {@code blosc_decompress_ctx} uses to process blocks in parallel.
 *
 * <p>Example usage via the compression SPI:
 * <pre>{@code
 * try (Decompressor decompressor = Decompressor.with(BloscDecompressOptions.class)
 *         .threads(4)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>Default settings:
 * <ul>
 *   <li>Worker threads: {@code 1}</li>
 * </ul>
 */
public final class BloscDecompressOptions implements DecompressionOptions {
    int threads = 1;

    /**
     * Creates a new {@code BloscDecompressOptions} builder initialized with default settings.
     */
    public BloscDecompressOptions() {
    }

    /**
     * Sets the number of internal worker threads used to decompress blocks in parallel.
     *
     * <p>C-Blosc rejects a count above {@code 256} ({@code BLOSC_MAX_THREADS}) when
     * decompression runs.
     *
     * @param threads number of worker threads ({@code >= 1})
     * @return this builder instance
     * @throws IllegalArgumentException if {@code threads} is less than {@code 1}
     */
    public BloscDecompressOptions threads(int threads) {
        if (threads <= 0) {
            throw new IllegalArgumentException("Blosc threads must be >= 1: " + threads);
        }
        this.threads = threads;
        return this;
    }

    /**
     * Builds a configured C-Blosc {@link Decompressor}.
     *
     * <p>The returned decompressor forwards {@code threads} to {@code blosc_decompress_ctx}.
     * Codec, shuffle, and type size are taken from the compressed frame.
     *
     * @return a new {@link Decompressor} configured with these options
     */
    @Override
    public Decompressor build() {
        return new BloscDecompressor(this.threads);
    }
}
