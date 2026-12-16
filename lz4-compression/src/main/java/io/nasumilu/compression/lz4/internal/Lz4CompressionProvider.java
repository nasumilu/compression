/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4.internal;

import io.nasumilu.compression.lz4.Lz4Options;
import io.nasumilu.compression.spi.CompressionProvider;

public final class Lz4CompressionProvider implements CompressionProvider<Lz4Options> {
    @Override
    public Class<Lz4Options> optionsType() {
        return Lz4Options.class;
    }

    @Override
    public Lz4Options newOptions() {
        return new Lz4Options();
    }
}
