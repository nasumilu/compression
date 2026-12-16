/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.brotli;

import io.nasumilu.compression.brotli.ffm.brotli_all_h;

/**
 * Encoder mode passed to Brotli as {@code BROTLI_PARAM_MODE}.
 *
 * <p>The mode tells the encoder what kind of input to expect and tunes literal
 * modeling for that input. {@link #GENERIC}, {@link #TEXT}, and {@link #FONT}
 * each write an RFC 7932 stream that a Brotli decoder can read.
 * {@link BrotliOptions} defaults to {@link #GENERIC}. Select another value with
 * {@link BrotliOptions#mode(BrotliMode)}, {@link BrotliOptions#forText()}, or
 * {@link BrotliOptions#forFont()}.
 *
 * @see BrotliOptions#mode(BrotliMode)
 */
public enum BrotliMode {
    /**
     * General-purpose mode for mixed or binary payloads ({@code BROTLI_MODE_GENERIC}).
     *
     * <p>The encoder starts with no assumption about the bytes. This is the
     * {@link BrotliOptions} default.
     */
    GENERIC(brotli_all_h.BROTLI_MODE_GENERIC()),

    /**
     * Mode for UTF-8 text ({@code BROTLI_MODE_TEXT}).
     *
     * <p>Biases literal modeling toward UTF-8 text, HTML, CSS, JavaScript, and JSON.
     * The encoder accepts any byte sequence. {@link BrotliOptions#forText()} selects
     * this mode.
     */
    TEXT(brotli_all_h.BROTLI_MODE_TEXT()),

    /**
     * Mode for WOFF 2.0 font payloads ({@code BROTLI_MODE_FONT}).
     *
     * <p>{@link BrotliOptions#forFont()} selects this mode.
     */
    FONT(brotli_all_h.BROTLI_MODE_FONT());

    private final int nativeCode;

    BrotliMode(int nativeCode) {
        this.nativeCode = nativeCode;
    }

    /**
     * Returns the {@code BrotliEncoderMode} value passed to {@code BrotliEncoderCompress}.
     *
     * @return the bundled encoder's mode constant for this value
     */
    int nativeCode() {
        return nativeCode;
    }
}
