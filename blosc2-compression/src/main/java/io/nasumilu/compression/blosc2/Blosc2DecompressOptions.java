/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.blosc2.internal.Blosc2Decompressor;

import java.util.logging.Logger;

/**
 * Fluent builder for configuring and constructing a C-Blosc2 {@link Decompressor}.
 *
 * <p>C-Blosc2 stores the codec, shuffle filter, and element stride in the compressed frame.
 * Decompression reads those from the frame header. The only setting configured here is the
 * number of worker threads the native decompression context uses to process blocks in parallel.
 *
 * <p>Example usage via the compression SPI:
 * <pre>{@code
 * try (Decompressor blosc2 = Decompressor.with(Blosc2DecompressOptions.class)
 *         .threads(4)
 *         .build()) {
 *     MemorySegment restored = blosc2.decompress(compressed, arena);
 * }
 * }</pre>
 *
 * <p>Default settings:
 * <ul>
 *   <li>Worker threads: {@code 1}</li>
 * </ul>
 */
public final class Blosc2DecompressOptions implements DecompressionOptions {

    private static final Logger log = Logger.getLogger(Blosc2DecompressOptions.class.getName());

    private int threads = 1;

    /**
     * Creates a new {@code Blosc2DecompressOptions} builder initialized with default settings.
     */
    public Blosc2DecompressOptions() {
    }

    /**
     * Sets the number of internal worker threads used to decompress blocks in parallel.
     *
     * @param threads number of worker threads ({@code 1..32767})
     * @return this builder instance
     * @throws IllegalArgumentException if {@code threads} is outside the range {@code 1..32767}
     */
    public Blosc2DecompressOptions threads(int threads) {
        if (threads <= 0 || threads > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Blosc2 threads must be between 1 and " + Short.MAX_VALUE + ": " + threads);
        }
        this.threads = threads;
        return this;
    }

    /**
     * Builds a configured C-Blosc2 {@link Decompressor} backed by an off-heap {@code blosc2_context}.
     * <p>
     * Callers should close the returned decompressor via {@code try-with-resources} when finished
     * to deterministically release native memory.
     *
     * @return a new {@link Decompressor} configured with these options
     */
    @Override
    public Decompressor build() {
        log.info(() -> String.format(
                "Building Blosc2Decompressor with effective settings: threads=%d",
                threads));

        return new Blosc2Decompressor((short) threads);
    }
}
