/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4.internal;

import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.lz4.ffm.LZ4F_decompressOptions_t;
import io.nasumilu.compression.lz4.ffm.LZ4F_frameInfo_t;
import io.nasumilu.compression.lz4.ffm.lz4frame_h;
import io.nasumilu.compression.spi.NativeLibraryLoader;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Lz4Decompressor implements Decompressor {
    private static final Cleaner CLEANER = Cleaner.create();

    static {
        NativeLibraryLoader.load(Lz4Decompressor.class, "/native/lz4", "lz4", System::load);
    }

    private final MemorySegment dctx;
    private final Cleaner.Cleanable cleanable;
    private final int skipChecksumsFlag;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public Lz4Decompressor(boolean skipChecksums) {
        this.skipChecksumsFlag = skipChecksums ? 1 : 0;

        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment dctxPtrHolder = scratch.allocate(ValueLayout.ADDRESS);
            long rc = lz4frame_h.LZ4F_createDecompressionContext(dctxPtrHolder, lz4frame_h.LZ4F_VERSION());
            Lz4Compressor.checkLz4F(rc);

            MemorySegment ptr = dctxPtrHolder.get(ValueLayout.ADDRESS, 0);
            this.dctx = ptr;
            this.cleanable = CLEANER.register(this, () -> lz4frame_h.LZ4F_freeDecompressionContext(ptr));
        }
    }

    @Override
    public MemorySegment decompress(MemorySegment compressedSrc, Arena outArena) {
        ensureOpen();
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = compressedSrc.byteSize();
        if (srcSize == 0) {
            return outArena.allocate(0);
        }

        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment frameInfo = LZ4F_frameInfo_t.allocate(scratch);
            MemorySegment srcSizePtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, srcSize);

            long headerHint = lz4frame_h.LZ4F_getFrameInfo(dctx, frameInfo, compressedSrc, srcSizePtr);
            Lz4Compressor.checkLz4F(headerHint);

            long headerConsumed = srcSizePtr.get(ValueLayout.JAVA_LONG, 0);
            long contentSize = LZ4F_frameInfo_t.contentSize(frameInfo);

            MemorySegment dOpts = LZ4F_decompressOptions_t.allocate(scratch);
            LZ4F_decompressOptions_t.skipChecksums(dOpts, skipChecksumsFlag);

            // Fast path: contentSize is stored in frame header
            if (contentSize > 0) {
                MemorySegment dst = outArena.allocate(contentSize);
                long remainingSrc = srcSize - headerConsumed;
                MemorySegment srcSlice = compressedSrc.asSlice(headerConsumed, remainingSrc);

                MemorySegment dstSizePtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, contentSize);
                MemorySegment chunkSrcSizePtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, remainingSrc);

                long status = lz4frame_h.LZ4F_decompress(dctx, dst, dstSizePtr, srcSlice, chunkSrcSizePtr, dOpts);
                Lz4Compressor.checkLz4F(status);

                if (status != 0) {
                    throw new IllegalArgumentException("Incomplete or truncated LZ4 frame (remaining hint: " + status + ")");
                }
                long written = dstSizePtr.get(ValueLayout.JAVA_LONG, 0);
                return dst.asSlice(0, written);
            }

            // Fallback streaming path: contentSize == 0 (unknown in header, e.g., CLI-generated frames)
            long capacity = Math.max(65536L, srcSize * 4);
            MemorySegment workBuf = scratch.allocate(capacity);
            long totalWritten = 0;
            long srcOffset = headerConsumed;

            while (srcOffset < srcSize) {
                if (totalWritten == capacity) {
                    capacity *= 2;
                    MemorySegment expanded = scratch.allocate(capacity);
                    MemorySegment.copy(workBuf, 0, expanded, 0, totalWritten);
                    workBuf = expanded;
                }

                long availDst = capacity - totalWritten;
                long availSrc = srcSize - srcOffset;

                MemorySegment dstSizePtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, availDst);
                MemorySegment chunkSrcSizePtr = scratch.allocateFrom(ValueLayout.JAVA_LONG, availSrc);

                long status = lz4frame_h.LZ4F_decompress(
                        dctx,
                        workBuf.asSlice(totalWritten, availDst),
                        dstSizePtr,
                        compressedSrc.asSlice(srcOffset, availSrc),
                        chunkSrcSizePtr,
                        dOpts);
                Lz4Compressor.checkLz4F(status);

                totalWritten += dstSizePtr.get(ValueLayout.JAVA_LONG, 0);
                srcOffset += chunkSrcSizePtr.get(ValueLayout.JAVA_LONG, 0);

                if (status == 0) {
                    break;
                }
            }

            MemorySegment out = outArena.allocate(totalWritten);
            MemorySegment.copy(workBuf, 0, out, 0, totalWritten);
            return out;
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

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Lz4Decompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
