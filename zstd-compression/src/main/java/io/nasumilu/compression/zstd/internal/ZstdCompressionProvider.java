/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zstd.internal;

import io.nasumilu.compression.spi.CompressionProvider;
import io.nasumilu.compression.zstd.ZstdOptions;

public final class ZstdCompressionProvider implements CompressionProvider<ZstdOptions> {
    @Override
    public Class<ZstdOptions> optionsType() {
        return ZstdOptions.class;
    }

    @Override
    public ZstdOptions newOptions() {
        return new ZstdOptions();
    }
}
