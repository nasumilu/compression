/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zlib.internal;

import io.nasumilu.compression.spi.CompressionProvider;
import io.nasumilu.compression.zlib.ZlibOptions;

public final class ZlibCompressionProvider implements CompressionProvider<ZlibOptions> {
    @Override
    public Class<ZlibOptions> optionsType() {
        return ZlibOptions.class;
    }

    @Override
    public ZlibOptions newOptions() {
        return new ZlibOptions();
    }
}
