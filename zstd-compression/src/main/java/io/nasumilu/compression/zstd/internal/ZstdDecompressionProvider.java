/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zstd.internal;

import io.nasumilu.compression.spi.DecompressionProvider;
import io.nasumilu.compression.zstd.ZstdDecompressOptions;

public final class ZstdDecompressionProvider implements DecompressionProvider<ZstdDecompressOptions> {
    @Override
    public Class<ZstdDecompressOptions> optionsType() {
        return ZstdDecompressOptions.class;
    }

    @Override
    public ZstdDecompressOptions newOptions() {
        return new ZstdDecompressOptions();
    }
}
