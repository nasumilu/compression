/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zlib.internal;

import io.nasumilu.compression.Decompressor;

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
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public final class ZlibDecompressor implements Decompressor {
    private static final Cleaner CLEANER = Cleaner.create();

    private final Inflater inflater;
    private final Cleaner.Cleanable cleanable;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public ZlibDecompressor(boolean nowrap) {
        Inflater inf = new Inflater(nowrap);
        this.inflater = inf;
        this.cleanable = CLEANER.register(this, inf::end);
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

        inflater.reset();
        inflater.setInput(compressedSrc.asByteBuffer());

        try (Arena scratch = Arena.ofConfined()) {
            long capacity = Math.max(65536L, srcSize * 4);
            MemorySegment workBuf = scratch.allocate(capacity);
            long totalWritten = 0;

            while (!inflater.finished()) {
                if (totalWritten == capacity) {
                    capacity *= 2;
                    MemorySegment expanded = scratch.allocate(capacity);
                    MemorySegment.copy(workBuf, 0, expanded, 0, totalWritten);
                    workBuf = expanded;
                }

                ByteBuffer outSlice = workBuf.asSlice(totalWritten, capacity - totalWritten).asByteBuffer();
                int inflated = inflater.inflate(outSlice);
                totalWritten += inflated;

                if (inflated == 0 && !inflater.finished()) {
                    if (inflater.needsInput()) {
                        throw new IllegalArgumentException("Truncated or incomplete Zlib stream");
                    }
                    if (inflater.needsDictionary()) {
                        throw new IllegalArgumentException("Unsupported preset dictionary in Zlib stream");
                    }
                }
            }

            if (inflater.getRemaining() > 0) {
                throw new IllegalArgumentException("Trailing unconsumed bytes after Zlib stream end");
            }

            MemorySegment result = outArena.allocate(totalWritten);
            MemorySegment.copy(workBuf, 0, result, 0, totalWritten);
            return result;
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("Corrupted Zlib stream: " + e.getMessage(), e);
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
            throw new IllegalStateException("ZlibDecompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
