/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.brotli.internal;

import io.nasumilu.compression.brotli.BrotliDecompressOptions;
import io.nasumilu.compression.spi.DecompressionProvider;

public final class BrotliDecompressionProvider implements DecompressionProvider<BrotliDecompressOptions> {
    @Override
    public Class<BrotliDecompressOptions> optionsType() {
        return BrotliDecompressOptions.class;
    }

    @Override
    public BrotliDecompressOptions newOptions() {
        return new BrotliDecompressOptions();
    }
}
