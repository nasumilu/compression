/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.lz4.internal.Lz4Compressor;

import java.util.Objects;
import java.util.logging.Logger;

/**
 * Fluent builder for an LZ4 frame {@link Compressor}.
 *
 * <p>Every setter is optional and returns this builder. {@link #build()} copies
 * the current level, checksums, block mode, and {@link Lz4BlockSize} into a
 * compressor that writes one LZ4 frame on each {@code compress} call. The frame
 * magic number is {@code 0x184D2204}, the same format the {@code lz4} command-line
 * tool reads and writes. The bundled library is LZ4 1.11.1. The compressor keeps
 * the settings from the {@link #build()} call that created it. The frame records
 * the checksum flags, the block mode, and the block size. A decompressor from
 * {@link Lz4DecompressOptions} reads those fields from the header.
 *
 * <pre>{@code
 * try (Compressor lz4 = Compressor.with(Lz4Options.class)
 *         .level(9)
 *         .checksum(true)
 *         .blockChecksum(true)
 *         .independentBlocks(true)
 *         .blockSize(Lz4BlockSize.MAX_1MB)
 *         .build()) {
 *     byte[] compressed = lz4.compress(data);
 * }
 * }</pre>
 *
 * <p>{@link Compressor#with(Class) Compressor.with(Lz4Options.class)} looks up
 * {@code Lz4CompressionProvider} and returns a builder at the defaults below.
 * {@link Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(Lz4Options.class, customizer)} applies the customizer and then
 * calls {@link #build()}. {@code new Lz4Options()} starts from those same defaults
 * when the caller already has this class.
 *
 * <p>Defaults:
 * <ul>
 *   <li>Level {@code 0}, fast LZ4. The accepted range is {@code 0} through {@code 12}.</li>
 *   <li>Content checksum enabled. The frame ends with an xxHash32 of the
 *       uncompressed payload.</li>
 *   <li>Block checksum disabled.</li>
 *   <li>Independent blocks. Each block is compressed on its own.</li>
 *   <li>Block size {@link Lz4BlockSize#DEFAULT}, a 64 KB maximum.</li>
 * </ul>
 *
 * <p>The {@link Compressor} from {@link #build()} accepts the shared inputs.
 * Each call runs {@code LZ4F_compressFrame} on the calling thread and writes the
 * uncompressed length into the frame header when that length is greater than zero.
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
 * When {@code LZ4F_compressFrame} reports an error, {@code compress} throws
 * {@link IllegalArgumentException} and includes the name from
 * {@code LZ4F_getErrorName}. The compressor holds no native context between calls.
 * {@link Compressor#close()} returns immediately, and try-with-resources remains
 * the usual shape. {@link #build()} loads the bundled {@code lz4} library the
 * first time this module uses it. Supported platforms and the required
 * {@code --enable-native-access=nasumilu.lz4.compression} flag are described
 * on the {@code nasumilu.lz4.compression} module.
 *
 * @see Lz4BlockSize
 * @see Lz4DecompressOptions
 * @see Compressor#with(Class)
 */
public final class Lz4Options implements CompressionOptions {

    private static final Logger log = Logger.getLogger(Lz4Options.class.getName());

    private int level = 0; // 0 and 1 = fast LZ4; 2..12 = LZ4HC
    private boolean contentChecksum = true;
    private boolean blockChecksum = false;
    private boolean independentBlocks = true;
    private Lz4BlockSize blockSize = Lz4BlockSize.DEFAULT;

    /**
     * Creates a builder with level {@code 0}, a content checksum, no per-block
     * checksum, independent blocks, and {@link Lz4BlockSize#DEFAULT}.
     */
    public Lz4Options() {
    }

    /**
     * Sets the compression level passed to {@code LZ4F_compressFrame}.
     *
     * <p>The level selects the encoder inside the bundled LZ4 1.11.1 frame API.
     * {@code LZ4F} uses fast LZ4 when the level is below {@code LZ4HC_CLEVEL_MIN}
     * ({@code 2}) and LZ4HC from that level upward:
     * <ul>
     *   <li>{@code 0} and {@code 1} select fast LZ4 with acceleration {@code 1}.
     *       {@code 0} is the builder default.</li>
     *   <li>{@code 2} selects the fastest LZ4HC mode ({@code LZ4HC_CLEVEL_MIN}).</li>
     *   <li>{@code 3} through {@code 9} trade speed for ratio. {@code 9} is
     *       {@code LZ4HC_CLEVEL_DEFAULT} in the bundled library.</li>
     *   <li>{@code 10} through {@code 12} use the optimal parser and are the
     *       slowest. {@code 10} is {@code LZ4HC_CLEVEL_OPT_MIN} and {@code 12} is
     *       {@code LZ4HC_CLEVEL_MAX}.</li>
     * </ul>
     *
     * @param level compression level from {@code 0} to {@code 12}
     * @return this builder
     * @throws IllegalArgumentException if {@code level} is outside {@code 0..12}
     */
    public Lz4Options level(int level) {
        if (level < 0 || level > 12) {
            throw new IllegalArgumentException("LZ4 compression level must be between 0 and 12: " + level);
        }
        this.level = level;
        return this;
    }

    /**
     * Enables or disables the content checksum, {@code LZ4F_contentChecksumFlag}.
     *
     * <p>When {@code contentChecksum} is {@code true}, the builder default, the
     * frame ends with an xxHash32 digest of the uncompressed payload, using seed
     * {@code 0}. A decompressor from {@link Lz4DecompressOptions} verifies that
     * digest unless {@link Lz4DecompressOptions#skipChecksums(boolean)} is
     * {@code true}. A failed check throws {@link IllegalArgumentException}.
     * When {@code contentChecksum} is {@code false}, the frame omits that digest.
     *
     * @param contentChecksum {@code true} to append an xxHash32 of the uncompressed
     *                        payload, {@code false} to omit it
     * @return this builder
     */
    public Lz4Options checksum(boolean contentChecksum) {
        this.contentChecksum = contentChecksum;
        return this;
    }

    /**
     * Enables or disables a checksum after each block, {@code LZ4F_blockChecksumFlag}.
     *
     * <p>When {@code blockChecksum} is {@code true}, each compressed block is
     * followed by an xxHash32 digest of that compressed block. The builder default
     * is {@code false}, which omits those digests. A decompressor verifies a block
     * digest when the frame carries one and
     * {@link Lz4DecompressOptions#skipChecksums(boolean)} is {@code false}.
     *
     * @param blockChecksum {@code true} to append an xxHash32 after each compressed
     *                      block, {@code false} to omit it
     * @return this builder
     */
    public Lz4Options blockChecksum(boolean blockChecksum) {
        this.blockChecksum = blockChecksum;
        return this;
    }

    /**
     * Sets whether each block is compressed on its own, {@code LZ4F_blockMode}.
     *
     * <p>When {@code independentBlocks} is {@code true}, the builder default, the
     * frame sets {@code LZ4F_blockIndependent}. Each block stands alone, so a
     * decoder can read one block without the blocks before it. When
     * {@code independentBlocks} is {@code false}, the frame sets
     * {@code LZ4F_blockLinked}. A block may reference up to 64 KB of the preceding
     * blocks, which usually improves the ratio of small blocks, and a decoder
     * reads the blocks in order.
     *
     * @param independentBlocks {@code true} for independent blocks, {@code false}
     *                          for linked blocks
     * @return this builder
     */
    @SuppressWarnings("unused")
    public Lz4Options independentBlocks(boolean independentBlocks) {
        this.independentBlocks = independentBlocks;
        return this;
    }

    /**
     * Sets the maximum uncompressed size of one frame block, {@code LZ4F_blockSizeID}.
     *
     * <p>The builder default is {@link Lz4BlockSize#DEFAULT}, which {@code LZ4F}
     * treats as 64 KB. A larger value can improve the ratio and increases the
     * memory reserved for one block on both sides. The chosen size is stored in
     * the frame descriptor. See {@link Lz4BlockSize} for the four defined maxima.
     *
     * @param blockSize the maximum block size to store in the frame
     * @return this builder
     * @throws NullPointerException if {@code blockSize} is {@code null}
     */
    public Lz4Options blockSize(Lz4BlockSize blockSize) {
        this.blockSize = Objects.requireNonNull(blockSize, "blockSize must not be null");
        return this;
    }

    /**
     * Returns a {@link Compressor} that writes one LZ4 frame per {@code compress}
     * call, using the level, checksums, block mode, and block size stored here.
     *
     * <p>The compressor copies those values at this call. The first successful
     * call in this module loads the bundled native library.
     *
     * @return an LZ4 frame compressor for the current settings
     * @see #level(int)
     * @see #checksum(boolean)
     * @see #blockChecksum(boolean)
     * @see #independentBlocks(boolean)
     * @see #blockSize(Lz4BlockSize)
     */
    @Override
    public Compressor build() {
        log.info(() -> String.format(
                "Building Lz4Options with effective settings: level=%d, contentChecksum=%s, blockChecksum=%s, independentBlocks=%s, blockSize=%s",
                level,
                contentChecksum,
                blockChecksum,
                independentBlocks,
                blockSize));
        return new Lz4Compressor(level, contentChecksum, blockChecksum, independentBlocks, blockSize.nativeCode());
    }
}
