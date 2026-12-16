/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2.internal;

import io.nasumilu.compression.blosc2.Blosc2Options;
import io.nasumilu.compression.spi.CompressionProvider;

public final class Blosc2CompressionProvider implements CompressionProvider<Blosc2Options> {
    @Override
    public Class<Blosc2Options> optionsType() {
        return Blosc2Options.class;
    }

    @Override
    public Blosc2Options newOptions() {
        return new Blosc2Options();
    }
}
