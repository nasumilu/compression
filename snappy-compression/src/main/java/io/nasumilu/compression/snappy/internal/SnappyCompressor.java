/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.snappy.internal;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.snappy.ffm.snappy_c_h;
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

public final class SnappyCompressor implements Compressor {
    static {
        NativeLibraryLoader.load(SnappyCompressor.class, "/native/snappy", "snappy", System::load);
    }

    public SnappyCompressor() {
    }

    @Override
    public MemorySegment compress(MemorySegment src, Arena outArena) {
        Objects.requireNonNull(src, "src must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = src.byteSize();
        long maxDstSize = snappy_c_h.snappy_max_compressed_length(srcSize);
        MemorySegment dst = outArena.allocate(maxDstSize);

        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment compressedLenPtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, maxDstSize);
            int status = snappy_c_h.snappy_compress(src, srcSize, dst, compressedLenPtr);
            if (status != snappy_c_h.SNAPPY_OK()) {
                throw new IllegalStateException("Snappy compression failed with status: " + status);
            }
            long written = compressedLenPtr.get(ValueLayout.JAVA_LONG, 0);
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

            MemorySegment src = in.map(FileChannel.MapMode.READ_ONLY, 0, in.size(), mapArena);
            MemorySegment compressed = compress(src, mapArena);
            ByteBuffer buf = compressed.asByteBuffer();
            while (buf.hasRemaining()) {
                out.write(buf);
            }
        }
    }
}
