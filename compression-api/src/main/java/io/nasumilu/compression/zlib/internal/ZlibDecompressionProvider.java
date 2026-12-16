/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zlib.internal;

import io.nasumilu.compression.spi.DecompressionProvider;
import io.nasumilu.compression.zlib.ZlibDecompressOptions;

public final class ZlibDecompressionProvider implements DecompressionProvider<ZlibDecompressOptions> {
    @Override
    public Class<ZlibDecompressOptions> optionsType() {
        return ZlibDecompressOptions.class;
    }

    @Override
    public ZlibDecompressOptions newOptions() {
        return new ZlibDecompressOptions();
    }
}
