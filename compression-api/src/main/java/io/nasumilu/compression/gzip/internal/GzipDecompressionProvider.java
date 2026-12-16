/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.gzip.internal;

import io.nasumilu.compression.gzip.GzipDecompressOptions;
import io.nasumilu.compression.spi.DecompressionProvider;

public final class GzipDecompressionProvider implements DecompressionProvider<GzipDecompressOptions> {
    @Override
    public Class<GzipDecompressOptions> optionsType() {
        return GzipDecompressOptions.class;
    }

    @Override
    public GzipDecompressOptions newOptions() {
        return new GzipDecompressOptions();
    }
}
