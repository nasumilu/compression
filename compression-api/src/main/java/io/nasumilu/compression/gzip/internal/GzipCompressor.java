/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.gzip.internal;

import io.nasumilu.compression.Compressor;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

public final class GzipCompressor implements Compressor {
    private static final Cleaner CLEANER = Cleaner.create();

    // Standard 10-byte RFC 1952 GZIP header (ID1=0x1f, ID2=0x8b, CM=8 DEFLATE, FLG=0, MTIME=0, XFL=0, OS=255)
    private static final byte[] GZIP_HEADER = {
            (byte) 0x1f, (byte) 0x8b, Deflater.DEFLATED, 0, 0, 0, 0, 0, 0, (byte) 0xff
    };
    private static final int GZIP_TRAILER_BYTES = 8;

    private final Deflater deflater;
    private final Cleaner.Cleanable cleanable;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public GzipCompressor(int level) {
        Deflater d = new Deflater(level, true);
        this.deflater = d;
        this.cleanable = CLEANER.register(this, d::end);
    }

    @Override
    public MemorySegment compress(MemorySegment src, Arena outArena) {
        ensureOpen();
        Objects.requireNonNull(src, "src must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = src.byteSize();
        // Worst-case deflate bound + 10-byte header + 8-byte trailer
        long maxDstSize = GZIP_HEADER.length + GZIP_TRAILER_BYTES + srcSize + (srcSize >> 12) + (srcSize >> 14) + 32;
        MemorySegment dst = outArena.allocate(maxDstSize);

        deflater.reset();
        CRC32 crc = new CRC32();

        ByteBuffer srcBuf = src.asByteBuffer();
        crc.update(srcBuf.duplicate());
        deflater.setInput(srcBuf);
        deflater.finish();

        ByteBuffer dstBuf = dst.asByteBuffer().order(ByteOrder.LITTLE_ENDIAN);
        dstBuf.put(GZIP_HEADER);

        while (!deflater.finished()) {
            int written = deflater.deflate(dstBuf, Deflater.NO_FLUSH);
            if (written == 0 && !deflater.finished()) {
                throw new IllegalStateException("Deflater stalled while compressing GZIP stream");
            }
        }

        dstBuf.putInt((int) crc.getValue());
        dstBuf.putInt((int) srcSize); // ISIZE = uncompressed size mod 2^32

        return dst.asSlice(0, dstBuf.position());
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

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("GzipCompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
