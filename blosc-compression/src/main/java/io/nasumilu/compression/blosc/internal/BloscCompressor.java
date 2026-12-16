/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc.internal;

import io.nasumilu.compression.Compressor;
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
 * Internal {@link Compressor} for Blosc v1 frames.
 *
 * <p>Loads the bundled {@code blosc} native library when the class is initialized.
 * Level, shuffle, type size, codec, block size, and thread count are fixed at
 * construction and forwarded to {@code blosc_compress_ctx}. Input larger than
 * {@code Integer.MAX_VALUE - BLOSC_MAX_OVERHEAD} is rejected.
 * {@link #compress(MemorySegment, Arena)} allocates its output in the caller-supplied
 * arena; the array, buffer, and file overloads use a confined scratch arena and
 * copy the result out.
 */
public final class BloscCompressor implements Compressor {
    static {
        NativeLibraryLoader.load(BloscCompressor.class, "/native/blosc", "blosc", System::load);
    }

    private static final long MAX_INPUT_SIZE = Integer.MAX_VALUE - blosc_h.BLOSC_MAX_OVERHEAD();

    private final int level;
    private final int shuffleCode;
    private final int typeSize;
    private final String codecName;
    private final int blockSize;
    private final int threads;

    public BloscCompressor(int level, int shuffleCode, int typeSize, String codecName, int blockSize, int threads) {
        this.level = level;
        this.shuffleCode = shuffleCode;
        this.typeSize = typeSize;
        this.codecName = codecName;
        this.blockSize = blockSize;
        this.threads = threads;
    }

    @Override
    public MemorySegment compress(MemorySegment src, Arena outArena) {
        Objects.requireNonNull(src, "src must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = src.byteSize();
        if (srcSize > MAX_INPUT_SIZE) {
            throw new IllegalArgumentException(
                    "Blosc v1 max input size exceeded: " + srcSize + " > " + MAX_INPUT_SIZE);
        }

        long maxDstSize = srcSize + blosc_h.BLOSC_MAX_OVERHEAD();
        MemorySegment dst = outArena.allocate(maxDstSize);

        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment codecStr = scratch.allocateFrom(codecName);
            int written = blosc_h.blosc_compress_ctx(
                    level,
                    shuffleCode,
                    typeSize,
                    srcSize,
                    src,
                    dst,
                    maxDstSize,
                    codecStr,
                    blockSize,
                    threads
            );
            if (written < 0) {
                throw new IllegalStateException("Blosc compression failed with error code: " + written);
            }
            if (written == 0 && srcSize > 0) {
                throw new IllegalStateException("Blosc output buffer too small (" + maxDstSize + " bytes)");
            }
            return dst.asSlice(0, written);
        }
    }

    @Override
    public byte[] compress(byte[] data) {
        Objects.requireNonNull(data, "data must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src = scratch.allocateFrom(ValueLayout.JAVA_BYTE, data);
            return compress(src, scratch).toArray(ValueLayout.JAVA_BYTE);
        }
    }

    @Override
    public ByteBuffer compress(ByteBuffer data) {
        Objects.requireNonNull(data, "data must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src;
            if (data.isDirect()) {
                // Slice to respect current position() and limit()
                src = MemorySegment.ofBuffer(data);
            } else {
                ByteBuffer dup = data.duplicate();
                src = scratch.allocate(dup.remaining());
                src.asByteBuffer().put(dup);
            }

            MemorySegment out = compress(src, scratch);
            ByteBuffer result = ByteBuffer.allocateDirect((int) out.byteSize());
            result.put(out.asByteBuffer()).flip();

            data.position(data.limit());
            return result;
        }
    }

    @Override
    @SuppressWarnings("ResultOfMethodCallIgnored")
    public void compress(Path srcPath, Path dstPath) throws IOException {
        Objects.requireNonNull(srcPath, "srcPath must not be null");
        Objects.requireNonNull(dstPath, "dstPath must not be null");

        try (FileChannel in = FileChannel.open(srcPath, StandardOpenOption.READ);
             FileChannel out = FileChannel.open(
                     dstPath,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING);
             Arena mapArena = Arena.ofConfined()) {

            long size = in.size();
            if (size > MAX_INPUT_SIZE) {
                throw new IllegalArgumentException(
                        "File exceeds Blosc v1 max single-frame size (" + MAX_INPUT_SIZE + " bytes): " + size);
            }

            MemorySegment src = in.map(FileChannel.MapMode.READ_ONLY, 0, size, mapArena);
            MemorySegment compressed = compress(src, mapArena);
            ByteBuffer buf = compressed.asByteBuffer();
            while (buf.hasRemaining()) {
                out.write(buf);
            }
        }
    }
}
