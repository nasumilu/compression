/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc.internal;

import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.blosc.ffm.blosc_h;
import io.nasumilu.compression.spi.NativeLibraryLoader;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

/**
 * Internal {@link Decompressor} for Blosc v1 frames.
 *
 * <p>Loads the bundled {@code blosc} native library when the class is initialized.
 * The thread count passed to the constructor is forwarded to {@code blosc_decompress_ctx}.
 * Each decompress method validates the compressed buffer and reads the uncompressed
 * size from the cbuffer header. {@link #decompress(MemorySegment, Arena)} allocates
 * its output in the caller-supplied arena; the array, buffer, and file overloads
 * use a confined scratch arena and copy the result out.
 */
public final class BloscDecompressor implements Decompressor {
    static {
        NativeLibraryLoader.load(BloscDecompressor.class, "/native/blosc", "blosc", System::load);
    }

    private final int threads;

    public BloscDecompressor(int threads) {
        this.threads = threads;
    }

    @Override
    public MemorySegment decompress(MemorySegment compressedSrc, Arena outArena) {
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = compressedSrc.byteSize();
        if (srcSize == 0) {
            return outArena.allocate(0);
        }

        long uncompressedSize;
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment nbytesPtr = scratch.allocate(ValueLayout.JAVA_LONG);
            MemorySegment cbytesPtr = scratch.allocate(ValueLayout.JAVA_LONG);
            MemorySegment blocksizePtr = scratch.allocate(ValueLayout.JAVA_LONG);

            int rc = blosc_h.blosc_cbuffer_validate(compressedSrc, srcSize, nbytesPtr);
            if (rc < 0) {
                throw new IllegalArgumentException("Invalid or corrupted Blosc frame (code " + rc + ")");
            }

            blosc_h.blosc_cbuffer_sizes(compressedSrc, nbytesPtr, cbytesPtr, blocksizePtr);
            uncompressedSize = nbytesPtr.get(ValueLayout.JAVA_LONG, 0);
        }

        if (uncompressedSize < 0 || uncompressedSize > Integer.MAX_VALUE) {
            throw new IllegalStateException("Invalid uncompressed size in Blosc header: " + uncompressedSize);
        }

        MemorySegment dst = outArena.allocate(uncompressedSize);
        int written = blosc_h.blosc_decompress_ctx(compressedSrc, dst, uncompressedSize, threads);
        if (written < 0) {
            throw new IllegalStateException("Blosc decompression failed with error code: " + written);
        }
        return dst.asSlice(0, written);
    }

    @Override
    public byte[] decompress(byte[] compressedData) {
        Objects.requireNonNull(compressedData, "compressedData must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src = scratch.allocateFrom(ValueLayout.JAVA_BYTE, compressedData);
            return decompress(src, scratch).toArray(ValueLayout.JAVA_BYTE);
        }
    }

    @Override
    public ByteBuffer decompress(ByteBuffer compressedData) {
        Objects.requireNonNull(compressedData, "compressedData must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src;
            if (compressedData.isDirect()) {
                src = MemorySegment.ofBuffer(compressedData);
            } else {
                ByteBuffer dup = compressedData.duplicate();
                src = scratch.allocate(dup.remaining());
                src.asByteBuffer().put(dup);
            }

            MemorySegment out = decompress(src, scratch);
            ByteBuffer result = ByteBuffer.allocateDirect((int) out.byteSize());
            result.put(out.asByteBuffer()).flip();

            compressedData.position(compressedData.limit());
            return result;
        }
    }

    @Override
    @SuppressWarnings("ResultOfMethodCallIgnored")
    public void decompress(Path compressedSrc, Path dstPath) throws IOException {
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(dstPath, "dstPath must not be null");

        try (FileChannel in = FileChannel.open(compressedSrc, StandardOpenOption.READ);
             FileChannel out = FileChannel.open(
                     dstPath,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING);
             Arena mapArena = Arena.ofConfined()) {

            MemorySegment src = in.map(FileChannel.MapMode.READ_ONLY, 0, in.size(), mapArena);
            MemorySegment decompressed = decompress(src, mapArena);
            ByteBuffer buf = decompressed.asByteBuffer();
            while (buf.hasRemaining()) {
                out.write(buf);
            }
        }
    }
}
