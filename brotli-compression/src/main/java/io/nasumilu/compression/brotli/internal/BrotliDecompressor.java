/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.brotli.internal;

import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.brotli.ffm.brotli_all_h;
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

public final class BrotliDecompressor implements Decompressor {
    static {
        NativeLibraryLoader.load(BrotliDecompressor.class, "/native/brotli", "brotli", System::load);
    }

    public BrotliDecompressor() {
    }

    @Override
    public MemorySegment decompress(MemorySegment compressedSrc, Arena outArena) {
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = compressedSrc.byteSize();
        if (srcSize == 0) {
            return outArena.allocate(0);
        }

        MemorySegment state = brotli_all_h.BrotliDecoderCreateInstance(
                MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL);
        if (state.equals(MemorySegment.NULL)) {
            throw new OutOfMemoryError("Failed to allocate BrotliDecoderState");
        }

        try (Arena scratch = Arena.ofConfined()) {
            long capacity = Math.max(65536L, srcSize * 4);
            MemorySegment workBuf = scratch.allocate(capacity);

            MemorySegment availInPtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, srcSize);
            MemorySegment nextInPtr = scratch.allocateFrom(ValueLayout.ADDRESS, compressedSrc);
            MemorySegment availOutPtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, capacity);
            MemorySegment nextOutPtr = scratch.allocateFrom(ValueLayout.ADDRESS, workBuf);
            MemorySegment totalOutPtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, 0L);

            while (true) {
                int result = brotli_all_h.BrotliDecoderDecompressStream(
                        state, availInPtr, nextInPtr, availOutPtr, nextOutPtr, totalOutPtr);

                if (result == brotli_all_h.BROTLI_DECODER_RESULT_SUCCESS()) {
                    long totalWritten = totalOutPtr.get(ValueLayout.JAVA_LONG, 0);
                    MemorySegment out = outArena.allocate(totalWritten);
                    MemorySegment.copy(workBuf, 0, out, 0, totalWritten);
                    return out;
                }

                if (result == brotli_all_h.BROTLI_DECODER_RESULT_NEEDS_MORE_OUTPUT()) {
                    long writtenSoFar = totalOutPtr.get(ValueLayout.JAVA_LONG, 0);
                    capacity *= 2;
                    MemorySegment expanded = scratch.allocate(capacity);
                    MemorySegment.copy(workBuf, 0, expanded, 0, writtenSoFar);
                    workBuf = expanded;

                    availOutPtr.set(ValueLayout.JAVA_LONG, 0, capacity - writtenSoFar);
                    nextOutPtr.set(ValueLayout.ADDRESS, 0, workBuf.asSlice(writtenSoFar, capacity - writtenSoFar));
                    continue;
                }

                if (result == brotli_all_h.BROTLI_DECODER_RESULT_NEEDS_MORE_INPUT()) {
                    throw new IllegalArgumentException("Truncated or incomplete Brotli stream");
                }

                int errCode = brotli_all_h.BrotliDecoderGetErrorCode(state);
                MemorySegment errStr = brotli_all_h.BrotliDecoderErrorString(errCode);
                String msg = errStr.equals(MemorySegment.NULL) ? "Unknown error" : errStr.reinterpret(256).getString(0);
                throw new IllegalArgumentException("Brotli decompression failed: " + msg);
            }
        } finally {
            brotli_all_h.BrotliDecoderDestroyInstance(state);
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
