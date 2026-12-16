/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.snappy.internal;

import io.nasumilu.compression.snappy.SnappyDecompressOptions;
import io.nasumilu.compression.spi.DecompressionProvider;

public final class SnappyDecompressionProvider implements DecompressionProvider<SnappyDecompressOptions> {
    @Override
    public Class<SnappyDecompressOptions> optionsType() {
        return SnappyDecompressOptions.class;
    }

    @Override
    public SnappyDecompressOptions newOptions() {
        return new SnappyDecompressOptions();
    }
}
