/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.brotli;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.brotli.internal.BrotliCompressor;

import java.util.Objects;
import java.util.logging.Logger;

/**
 * Fluent builder for a Brotli {@link Compressor}.
 *
 * <p>Every setter is optional and returns this builder. {@link #build()} copies the
 * current quality, LZ77 window, and {@link BrotliMode} into a compressor that writes
 * one finished Brotli stream (RFC 7932) on each {@code compress} call. The bundled
 * encoder is Brotli 1.2.1. The compressor keeps the quality, window bits, and mode
 * from the {@link #build()} call that created it.
 *
 * <pre>{@code
 * try (Compressor brotli = Compressor.with(BrotliOptions.class)
 *         .quality(6)
 *         .forText()
 *         .windowBits(22)
 *         .build()) {
 *     byte[] compressed = brotli.compress(data);
 * }
 * }</pre>
 *
 * <p>{@link Compressor#with(Class) Compressor.with(BrotliOptions.class)} looks up
 * {@code BrotliCompressionProvider} and returns a builder at the defaults below.
 * {@link Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(BrotliOptions.class, customizer)} applies the customizer and then
 * calls {@link #build()}. {@code new BrotliOptions()} starts from those same defaults
 * when the caller already has this class.
 *
 * <p>Defaults:
 * <ul>
 *   <li>Quality {@code 6}. The accepted range is {@code 0} through {@code 11}.
 *       {@code 0} is the fastest setting and {@code 11} is the slowest.</li>
 *   <li>Window bits {@code 22}. The window length is {@code (1 << windowBits) - 16}
 *       bytes, so the default is 4 MiB minus 16 bytes. The accepted range is
 *       {@code 10} through {@code 24}.</li>
 *   <li>Mode {@link BrotliMode#GENERIC}.</li>
 * </ul>
 *
 * <p>The {@link Compressor} from {@link #build()} accepts the shared inputs:
 * <ul>
 *   <li>{@link Compressor#compress(byte[])} returns a new byte array.</li>
 *   <li>{@link Compressor#compress(java.nio.ByteBuffer)} reads the bytes from the
 *       buffer's position to its limit. A direct buffer's remaining bytes are read
 *       from that buffer. A heap buffer's remaining bytes are copied first. The
 *       method returns a new direct buffer, flipped and ready to read, and sets the
 *       input buffer's position to its limit.</li>
 *   <li>{@link Compressor#compress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       allocates the compressed bytes in {@code outArena} and returns the slice
 *       that holds them.</li>
 *   <li>{@link Compressor#compress(java.nio.file.Path, java.nio.file.Path)} maps the
 *       source file, compresses that mapping, and writes the destination, creating
 *       the file or truncating an existing one. It throws {@link java.io.IOException}
 *       when a path cannot be opened, mapped, or written.</li>
 * </ul>
 *
 * <p>A {@code null} argument to {@code compress} throws {@link NullPointerException}.
 * When the native encoder reports failure, {@code compress} throws
 * {@link IllegalStateException}. {@link Compressor#close()} returns immediately:
 * each {@code compress} call allocates its encoder state and frees that state
 * before it returns. {@link #build()} loads the bundled {@code brotli} library the
 * first time this module uses it. Supported platforms and the required
 * {@code --enable-native-access=nasumilu.brotli.compression} flag are described
 * on the {@code nasumilu.brotli.compression} module.
 *
 * @see BrotliMode
 * @see BrotliDecompressOptions
 * @see Compressor#with(Class)
 */
public final class BrotliOptions implements CompressionOptions {

    private static final Logger log = Logger.getLogger(BrotliOptions.class.getName());

    private int quality = 6; // Practical web/API default (full range 0..11; 11 is very slow)
    private int windowBits = 22; // (1 << 22) - 16 bytes; legal range 10..24
    private BrotliMode mode = BrotliMode.GENERIC;

    /**
     * Creates a builder with quality {@code 6}, window bits {@code 22}, and
     * {@link BrotliMode#GENERIC}.
     */
    public BrotliOptions() {
    }

    /**
     * Sets the compression quality, {@code BROTLI_PARAM_QUALITY}.
     *
     * <p>A higher quality spends more CPU and usually writes a smaller stream.
     * Levels {@code 0} through {@code 6} suit dynamic payloads. The builder default
     * is {@code 6}. Levels {@code 9} through {@code 11} spend more CPU for a smaller
     * result on static assets. In the bundled Brotli 1.2.1 encoder the levels behave
     * as follows:
     * <ul>
     *   <li>{@code 0} compresses in one fast pass.</li>
     *   <li>{@code 1} compresses in two fast passes.</li>
     *   <li>{@code 0} through {@code 2} use a fixed set of entropy codes.</li>
     *   <li>{@code 3} builds entropy codes from the input and keeps the input in one block.</li>
     *   <li>{@code 4} starts splitting the input into blocks.</li>
     *   <li>{@code 5} and {@code 6} add literal context modeling and a wider
     *       backward-reference search.</li>
     *   <li>{@code 7} through {@code 9} use a heavier literal context model.</li>
     *   <li>{@code 10} and {@code 11} run the slowest backward-reference search.
     *       {@code 11} considers longer matches and more candidates than {@code 10}.
     *       {@code 11} is also {@code BROTLI_DEFAULT_QUALITY} in the bundled encoder.</li>
     * </ul>
     *
     * @param quality compression quality from {@code 0} to {@code 11}
     * @return this builder
     * @throws IllegalArgumentException if {@code quality} is outside {@code 0..11}
     */
    public BrotliOptions quality(int quality) {
        if (quality < 0 || quality > 11) {
            throw new IllegalArgumentException("Brotli quality must be between 0 and 11: " + quality);
        }
        this.quality = quality;
        return this;
    }

    /**
     * Sets the base-2 logarithm of the LZ77 sliding window, {@code BROTLI_PARAM_LGWIN}.
     *
     * <p>The window length in bytes is {@code (1 << windowBits) - 16}:
     * 1,008 bytes at {@code 10}, 4 MiB minus 16 bytes at {@code 22}, and 16 MiB minus
     * 16 bytes at {@code 24}. The builder default is {@code 22}. A larger window can
     * copy from farther back in a long input, and the encoder and any decoder of that
     * stream retain a buffer of about that length. The bundled encoder may shrink the
     * window when the input is much smaller than the configured length. The length
     * that is used is stored in the stream header. A decompressor from
     * {@link BrotliDecompressOptions} reads that length from the header.
     *
     * @param windowBits window-size logarithm from {@code 10} to {@code 24}
     * @return this builder
     * @throws IllegalArgumentException if {@code windowBits} is outside {@code 10..24}
     */
    public BrotliOptions windowBits(int windowBits) {
        if (windowBits < 10 || windowBits > 24) {
            throw new IllegalArgumentException("Brotli windowBits must be between 10 and 24: " + windowBits);
        }
        this.windowBits = windowBits;
        return this;
    }

    /**
     * Sets the encoder mode, {@code BROTLI_PARAM_MODE}.
     *
     * <p>{@link BrotliMode#GENERIC} treats the payload as mixed or binary data and is
     * the builder default. {@link BrotliMode#TEXT} tunes literal modeling for UTF-8
     * text, HTML, CSS, JavaScript, and JSON. {@link BrotliMode#FONT} tunes it for
     * WOFF 2.0 fonts. {@link #forText()} and {@link #forFont()} select the last two.
     * Each mode writes an RFC 7932 stream, so a Brotli decoder can read all three.
     *
     * @param mode the encoder mode to use
     * @return this builder
     * @throws NullPointerException if {@code mode} is {@code null}
     */
    public BrotliOptions mode(BrotliMode mode) {
        this.mode = Objects.requireNonNull(mode, "mode must not be null");
        return this;
    }

    /**
     * Sets the encoder mode to {@link BrotliMode#TEXT}.
     *
     * <p>Select this for UTF-8 text, HTML, CSS, JavaScript, and JSON.
     * This is equivalent to {@code mode(BrotliMode.TEXT)}. A later {@link #mode(BrotliMode)}
     * call replaces it.
     *
     * @return this builder
     */
    public BrotliOptions forText() {
        return mode(BrotliMode.TEXT);
    }

    /**
     * Sets the encoder mode to {@link BrotliMode#FONT}.
     *
     * <p>Select this for WOFF 2.0 font payloads.
     * This is equivalent to {@code mode(BrotliMode.FONT)}. A later {@link #mode(BrotliMode)}
     * call replaces it.
     *
     * @return this builder
     */
    public BrotliOptions forFont() {
        return mode(BrotliMode.FONT);
    }

    /**
     * Returns a {@link Compressor} that writes one finished Brotli stream per
     * {@code compress} call, using the quality, window bits, and mode stored here.
     *
     * <p>The compressor copies those three values at this call. The effective
     * settings are logged through {@code java.util.logging} at {@code INFO}, on
     * the logger named {@code io.nasumilu.compression.brotli.BrotliOptions}.
     * The first successful call in this module loads the bundled native library.
     *
     * @return a Brotli compressor for the current settings
     * @see #quality(int)
     * @see #windowBits(int)
     * @see #mode(BrotliMode)
     */
    @Override
    public Compressor build() {
        log.info(() -> String.format(
                "Building BrotliOptions with effective settings: quality=%d, windowBits=%d, mode=%s",
                quality,
                windowBits,
                mode));
        return new BrotliCompressor(quality, windowBits, mode.nativeCode());
    }
}
