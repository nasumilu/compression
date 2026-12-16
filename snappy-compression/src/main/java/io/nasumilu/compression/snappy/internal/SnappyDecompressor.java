/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.snappy.internal;

import io.nasumilu.compression.Decompressor;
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

public final class SnappyDecompressor implements Decompressor {
    static {
        NativeLibraryLoader.load(SnappyDecompressor.class, "/native/snappy", "snappy", System::load);
    }

    private final boolean validateBuffer;

    public SnappyDecompressor(boolean validateBuffer) {
        this.validateBuffer = validateBuffer;
    }

    @Override
    public MemorySegment decompress(MemorySegment compressedSrc, Arena outArena) {
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = compressedSrc.byteSize();
        if (srcSize == 0) {
            return outArena.allocate(0);
        }

        if (validateBuffer) {
            int valid = snappy_c_h.snappy_validate_compressed_buffer(compressedSrc, srcSize);
            if (valid != snappy_c_h.SNAPPY_OK()) {
                throw new IllegalArgumentException("Invalid or corrupted Snappy buffer (status " + valid + ")");
            }
        }

        long uncompressedSize;
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment lenPtr = scratch.allocate(ValueLayout.JAVA_LONG);
            int status = snappy_c_h.snappy_uncompressed_length(compressedSrc, srcSize, lenPtr);
            if (status != snappy_c_h.SNAPPY_OK()) {
                throw new IllegalArgumentException("Failed to read Snappy uncompressed length (status " + status + ")");
            }
            uncompressedSize = lenPtr.get(ValueLayout.JAVA_LONG, 0);
        }

        MemorySegment dst = outArena.allocate(uncompressedSize);
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment outLenPtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, uncompressedSize);
            int status = snappy_c_h.snappy_uncompress(compressedSrc, srcSize, dst, outLenPtr);
            if (status != snappy_c_h.SNAPPY_OK()) {
                throw new IllegalArgumentException("Snappy decompression failed with status: " + status);
            }
            long written = outLenPtr.get(ValueLayout.JAVA_LONG, 0);
            return dst.asSlice(0, written);
        }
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
