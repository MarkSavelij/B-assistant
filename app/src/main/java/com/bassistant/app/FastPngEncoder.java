/*
 * SPDX-FileCopyrightText: 2026 B-assistant contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package com.bassistant.app;

import android.graphics.Bitmap;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Writes a full-resolution, 100% lossless 32-bit RGBA PNG using zlib {@link Deflater#BEST_SPEED}
 * (level 1) streamed directly into {@code IDAT} chunks.
 *
 * <p>On device benchmarks (1080x2400), this encodes 5-10x faster than {@code Bitmap.CompressFormat}
 * PNG/WEBP_LOSSLESS (~30-70 ms vs 320-610 ms) while producing a compact (~70-400 KB) standard PNG
 * accepted natively by Google Lens.
 */
public final class FastPngEncoder {
    private static final int WRITE_BUFFER_BYTES = 128 * 1024;
    private static final int ROWS_PER_BATCH = 32;
    private static final int DEFLATE_BUFFER_BYTES = 64 * 1024;

    private static final byte[] PNG_SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final byte[] PNG_IHDR = {'I', 'H', 'D', 'R'};
    private static final byte[] PNG_IDAT = {'I', 'D', 'A', 'T'};
    private static final byte[] PNG_IEND_CHUNK = {
            0, 0, 0, 0, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42, 0x60, (byte) 0x82
    };

    private FastPngEncoder() {}

    /**
     * Encodes an {@link Bitmap.Config#ARGB_8888} bitmap to {@code outputFile} as a lossless PNG.
     * Does not recycle {@code bitmap}; the caller owns its lifecycle.
     */
    public static boolean encode(Bitmap bitmap, File outputFile) throws IOException {
        if (bitmap == null) {
            return false;
        }

        final int width = bitmap.getWidth();
        final int height = bitmap.getHeight();
        final int rowBytes = width * 4;
        final int stride = rowBytes + 1;

        final var pixels = new byte[rowBytes * height];
        bitmap.copyPixelsToBuffer(ByteBuffer.wrap(pixels));

        final var deflater = new Deflater(Deflater.BEST_SPEED);
        final var inBuf = new byte[ROWS_PER_BATCH * stride];
        final var outBuf = new byte[DEFLATE_BUFFER_BYTES];
        final var crc = new CRC32();

        try (var out = new BufferedOutputStream(
                new FileOutputStream(outputFile), WRITE_BUFFER_BYTES)) {
            out.write(PNG_SIGNATURE);
            writeIhdr(out, width, height);

            for (int y = 0; y < height; y += ROWS_PER_BATCH) {
                final int rows = Math.min(ROWS_PER_BATCH, height - y);
                int dst = 0;
                int src = y * rowBytes;

                for (int r = 0; r < rows; r++) {
                    inBuf[dst++] = 0; // PNG filter type: None
                    System.arraycopy(pixels, src, inBuf, dst, rowBytes);
                    dst += rowBytes;
                    src += rowBytes;
                }

                deflater.setInput(inBuf, 0, dst);
                while (!deflater.needsInput()) {
                    final int n = deflater.deflate(outBuf);
                    if (n > 0) {
                        writeIdatChunk(out, outBuf, n, crc);
                    }
                }
            }

            deflater.finish();
            while (!deflater.finished()) {
                final int n = deflater.deflate(outBuf);
                if (n > 0) {
                    writeIdatChunk(out, outBuf, n, crc);
                }
            }

            out.write(PNG_IEND_CHUNK);
        } finally {
            deflater.end();
        }

        return outputFile.isFile() && outputFile.length() > 32;
    }

    private static void writeIhdr(OutputStream out, int width, int height) throws IOException {
        final var data = new byte[13];
        putIntBE(data, 0, width);
        putIntBE(data, 4, height);
        data[8] = 8; // bit depth: 8 bits per channel
        data[9] = 6; // color type: RGBA (32-bit truecolor with alpha)
        data[10] = 0; // compression: deflate
        data[11] = 0; // filter: adaptive
        data[12] = 0; // interlace: none

        final var crc = new CRC32();
        crc.update(PNG_IHDR);
        crc.update(data);

        writeIntBE(out, 13);
        out.write(PNG_IHDR);
        out.write(data);
        writeIntBE(out, (int) crc.getValue());
    }

    private static void writeIdatChunk(OutputStream out, byte[] buf, int len, CRC32 crc)
            throws IOException {
        crc.reset();
        crc.update(PNG_IDAT);
        crc.update(buf, 0, len);
        writeIntBE(out, len);
        out.write(PNG_IDAT);
        out.write(buf, 0, len);
        writeIntBE(out, (int) crc.getValue());
    }

    private static void writeIntBE(OutputStream out, int value) throws IOException {
        out.write((value >>> 24) & 0xFF);
        out.write((value >>> 16) & 0xFF);
        out.write((value >>> 8) & 0xFF);
        out.write(value & 0xFF);
    }

    private static void putIntBE(byte[] buf, int offset, int value) {
        buf[offset] = (byte) ((value >>> 24) & 0xFF);
        buf[offset + 1] = (byte) ((value >>> 16) & 0xFF);
        buf[offset + 2] = (byte) ((value >>> 8) & 0xFF);
        buf[offset + 3] = (byte) (value & 0xFF);
    }
}
