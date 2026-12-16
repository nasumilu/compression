/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import org.jspecify.annotations.NullMarked;

/**
 * Shared compression API and the JDK gzip and zlib engines.
 *
 * <p>Application code compresses and decompresses through
 * {@link io.nasumilu.compression.Compressor} and
 * {@link io.nasumilu.compression.Decompressor}. {@code Compressor.with} and
 * {@code Decompressor.with} select a service provider by the options class.
 * Each {@code compress} or {@code decompress} call reads one buffer or one file
 * and writes one finished result. The same engines accept a {@code byte[]}, a
 * {@link java.nio.ByteBuffer}, a {@link java.lang.foreign.MemorySegment} allocated
 * into a caller {@link java.lang.foreign.Arena}, or a pair of {@link java.nio.file.Path}
 * values.
 *
 * <p>Gzip and zlib are built in. Both use {@link java.util.zip.Deflater} and
 * {@link java.util.zip.Inflater} from the JDK. This module does not load a native
 * library and does not need {@code --enable-native-access}.
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(GzipOptions.class)
 *         .level(6)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(GzipDecompressOptions.class)
 *         .verifyChecksum(true)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 *
 * try (Compressor compressor = Compressor.with(ZlibOptions.class)
 *         .level(6)
 *         .strategy(ZlibStrategy.DEFAULT)
 *         .nowrap(false)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 * }</pre>
 *
 * <p>A modular application that uses those built-in formats requires this module:
 * <pre>{@code
 * module com.example.app {
 *     requires nasumilu.compression;
 * }
 * }</pre>
 *
 * <p>A codec module such as {@code nasumilu.zstd.compression} adds its own options
 * classes. Application code that names one of those classes also requires the codec
 * module. The codec module {@code provides}
 * {@link io.nasumilu.compression.spi.CompressionProvider} and
 * {@link io.nasumilu.compression.spi.DecompressionProvider}. This module {@code uses}
 * both services. {@code Compressor.with} and {@code Decompressor.with} look the
 * providers up by options class. A resolved graph that lacks a provider for the
 * requested class throws {@link IllegalArgumentException}. Provider classes are
 * declared with {@code provides} and listed in {@code META-INF/services} in each
 * provider JAR. {@link io.nasumilu.compression.spi.ProviderRegistry} loads each
 * service once, when that class is initialized.
 *
 * <p>{@code @}{@link org.jspecify.annotations.NullMarked NullMarked} applies to every
 * package in this module, so reference types in the exported API are non-null unless a
 * member says otherwise. This module requires {@code org.jspecify} for that annotation.
 *
 * <p>The exported package {@code io.nasumilu.compression} contains the engine contracts:
 * <ul>
 *   <li>{@link io.nasumilu.compression.Compressor} compresses one input per call.
 *       {@link io.nasumilu.compression.Compressor#with(Class)} returns a builder.
 *       {@link io.nasumilu.compression.Compressor#with(Class, java.util.function.Consumer)}
 *       applies a customizer and returns the built engine. The default
 *       {@link io.nasumilu.compression.Compressor#close()} returns immediately.</li>
 *   <li>{@link io.nasumilu.compression.Decompressor} decompresses one input per call.
 *       {@link io.nasumilu.compression.Decompressor#with(Class)} returns a builder.
 *       There is no customizer overload. The default
 *       {@link io.nasumilu.compression.Decompressor#close()} returns immediately.</li>
 *   <li>{@link io.nasumilu.compression.CompressionOptions} is the builder contract for
 *       compression. {@code build()} returns a {@code Compressor}.</li>
 *   <li>{@link io.nasumilu.compression.DecompressionOptions} is the builder contract for
 *       decompression. {@code build()} returns a {@code Decompressor}.</li>
 * </ul>
 *
 * <p>The exported package {@code io.nasumilu.compression.gzip} contains the RFC 1952
 * gzip builders:
 * <ul>
 *   <li>{@link io.nasumilu.compression.gzip.GzipOptions} configures compression.
 *       The only setting is the deflate level. The default is {@code -1}, the JDK
 *       default, which {@link java.util.zip.Deflater} treats as level {@code 6}.
 *       Accepted values are {@code -1} and {@code 0} through {@code 9}. Level
 *       {@code 0} stores the payload. {@code level} throws
 *       {@link IllegalArgumentException} outside that range. Each call writes one
 *       gzip member: a fixed 10-byte header ({@code 1F 8B 08}, flags {@code 0},
 *       modification time {@code 0}, extra flags {@code 0}, operating system
 *       {@code 255}), a raw deflate body, and an 8-byte trailer with the CRC32 of
 *       the uncompressed bytes and the uncompressed length modulo {@code 2^32}.</li>
 *   <li>{@link io.nasumilu.compression.gzip.GzipDecompressOptions} configures
 *       decompression. {@code verifyChecksum} defaults to {@code true}, so the
 *       trailer CRC32 and ISIZE are checked. The decoder accepts optional extra,
 *       name, comment, and header-CRC fields. The header CRC is skipped. A
 *       zero-length buffer decompresses to an empty result. A truncated member, a
 *       wrong magic number, a compression method other than deflate, a corrupt
 *       deflate stream, or a failed trailer check throws
 *       {@link IllegalArgumentException}.</li>
 * </ul>
 *
 * <p>The exported package {@code io.nasumilu.compression.zlib} contains the RFC 1950
 * zlib and raw deflate builders:
 * <ul>
 *   <li>{@link io.nasumilu.compression.zlib.ZlibOptions} configures compression.
 *       Defaults are level {@code -1} (JDK level {@code 6}),
 *       {@link io.nasumilu.compression.zlib.ZlibStrategy#DEFAULT}, and
 *       {@code nowrap} {@code false}. {@code nowrap} {@code false} writes an
 *       RFC 1950 zlib wrapper (CMF/FLG header and Adler-32 trailer).
 *       {@code nowrap} {@code true} writes a raw RFC 1951 deflate stream.
 *       {@code level} accepts {@code -1} and {@code 0} through {@code 9} and throws
 *       {@link IllegalArgumentException} outside that range. {@code strategy}
 *       throws {@link NullPointerException} when the argument is {@code null}.</li>
 *   <li>{@link io.nasumilu.compression.zlib.ZlibDecompressOptions} configures
 *       decompression. {@code nowrap} defaults to {@code false} and must match the
 *       stream that was written. A zero-length buffer decompresses to an empty
 *       result. A truncated stream, a preset dictionary, bytes left after the
 *       finished stream, or a corrupt stream throws
 *       {@link IllegalArgumentException}.</li>
 *   <li>{@link io.nasumilu.compression.zlib.ZlibStrategy} selects
 *       {@link java.util.zip.Deflater#DEFAULT_STRATEGY},
 *       {@link java.util.zip.Deflater#FILTERED}, or
 *       {@link java.util.zip.Deflater#HUFFMAN_ONLY}.</li>
 * </ul>
 *
 * <p>The exported package {@code io.nasumilu.compression.spi} contains the provider
 * contracts:
 * <ul>
 *   <li>{@link io.nasumilu.compression.spi.CompressionProvider} supplies one
 *       {@link io.nasumilu.compression.CompressionOptions} type.
 *       {@code optionsType()} is the class {@code Compressor.with} selects, and
 *       {@code newOptions()} returns a builder at that type's defaults.</li>
 *   <li>{@link io.nasumilu.compression.spi.DecompressionProvider} supplies one
 *       {@link io.nasumilu.compression.DecompressionOptions} type in the same way.</li>
 *   <li>{@link io.nasumilu.compression.spi.ProviderRegistry} is the lookup behind
 *       {@code Compressor.with} and {@code Decompressor.with}. The registry keeps
 *       one provider for each options class.</li>
 *   <li>{@link io.nasumilu.compression.spi.NativeLibraryLoader} extracts a bundled
 *       native library for a codec module and passes the extracted path to a
 *       caller-supplied loader, typically {@code System::load}, so the restricted
 *       call is attributed to that codec module.</li>
 * </ul>
 *
 * <p>The module provides {@link io.nasumilu.compression.spi.CompressionProvider} with
 * {@link io.nasumilu.compression.gzip.internal.GzipCompressionProvider} and
 * {@link io.nasumilu.compression.zlib.internal.ZlibCompressionProvider}. It provides
 * {@link io.nasumilu.compression.spi.DecompressionProvider} with
 * {@link io.nasumilu.compression.gzip.internal.GzipDecompressionProvider} and
 * {@link io.nasumilu.compression.zlib.internal.ZlibDecompressionProvider}.
 * {@code GzipCompressionProvider.optionsType()} is
 * {@link io.nasumilu.compression.gzip.GzipOptions GzipOptions.class}.
 * {@code ZlibCompressionProvider.optionsType()} is
 * {@link io.nasumilu.compression.zlib.ZlibOptions ZlibOptions.class}.
 * {@code GzipDecompressionProvider.optionsType()} is
 * {@link io.nasumilu.compression.gzip.GzipDecompressOptions GzipDecompressOptions.class}.
 * {@code ZlibDecompressionProvider.optionsType()} is
 * {@link io.nasumilu.compression.zlib.ZlibDecompressOptions ZlibDecompressOptions.class}.
 * Each {@code newOptions()} returns a builder at the defaults above. The provider
 * classes and the {@code GzipCompressor}, {@code GzipDecompressor},
 * {@code ZlibCompressor}, and {@code ZlibDecompressor} implementations stay in the
 * unexported {@code internal} packages. Those packages are omitted from the
 * published Javadoc.
 *
 * <p>Each gzip or zlib engine holds one {@link java.util.zip.Deflater} or
 * {@link java.util.zip.Inflater}. {@code build()} captures the builder settings in
 * that object. Later changes to the builder do not affect an engine already
 * returned. Each call resets the JDK object and finishes one member on the calling
 * thread. The engines are not safe for concurrent calls on the same instance.
 * {@code close()} ends the JDK object and is safe to call more than once. A later
 * {@code compress} or {@code decompress} throws {@link IllegalStateException}. A
 * cleaner also ends the JDK object when {@code close} is skipped. A {@code null}
 * argument throws {@link NullPointerException}. A {@code byte[]} or
 * {@link java.nio.ByteBuffer} result is a new buffer. A {@code ByteBuffer} call
 * reads the bytes from the buffer's position to its limit, returns a new direct
 * buffer that is flipped and ready to read, and sets the input buffer's position
 * to its limit when the call returns. A {@link java.lang.foreign.MemorySegment}
 * call reads the whole segment and allocates the result in the arena the caller
 * passes. A segment or mapped file longer than {@code Integer.MAX_VALUE} bytes
 * throws {@link IllegalStateException}, because the JDK deflater reads the bytes
 * through a {@link java.nio.ByteBuffer}. A path call maps the source file and
 * writes the destination, creating the file or truncating an existing one. It
 * throws {@link java.io.IOException} when a path cannot be opened, mapped, or
 * written.
 */
@NullMarked
module nasumilu.compression {

    requires org.jspecify;

    exports io.nasumilu.compression;
    exports io.nasumilu.compression.spi;
    exports io.nasumilu.compression.gzip;
    exports io.nasumilu.compression.zlib;

    uses io.nasumilu.compression.spi.CompressionProvider;
    uses io.nasumilu.compression.spi.DecompressionProvider;

    provides io.nasumilu.compression.spi.CompressionProvider
            with io.nasumilu.compression.gzip.internal.GzipCompressionProvider,
                    io.nasumilu.compression.zlib.internal.ZlibCompressionProvider;

    provides io.nasumilu.compression.spi.DecompressionProvider
            with io.nasumilu.compression.gzip.internal.GzipDecompressionProvider,
                    io.nasumilu.compression.zlib.internal.ZlibDecompressionProvider;
}
