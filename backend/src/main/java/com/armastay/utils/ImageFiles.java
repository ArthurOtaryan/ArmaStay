package com.armastay.utils;

import com.armastay.exception.OurException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public final class ImageFiles {

    private ImageFiles() {
    }

    public static void requireImage(MultipartFile photo) {
        if (photo == null || photo.isEmpty()) {
            throw new OurException("Photo is required");
        }
        byte[] header;
        try {
            header = photo.getBytes();
        } catch (IOException e) {
            throw new OurException("Only JPEG, PNG and WebP images are allowed");
        }
        if (!isJpeg(header) && !isPng(header) && !isWebp(header)) {
            throw new OurException("Only JPEG, PNG and WebP images are allowed");
        }
    }

    static boolean isJpeg(byte[] header) {
        return header != null
                && header.length >= 3
                && (header[0] & 0xFF) == 0xFF
                && (header[1] & 0xFF) == 0xD8
                && (header[2] & 0xFF) == 0xFF;
    }

    static boolean isPng(byte[] header) {
        return header != null
                && header.length >= 8
                && (header[0] & 0xFF) == 0x89
                && header[1] == 0x50
                && header[2] == 0x4E
                && header[3] == 0x47
                && header[4] == 0x0D
                && header[5] == 0x0A
                && header[6] == 0x1A
                && header[7] == 0x0A;
    }

    static boolean isWebp(byte[] header) {
        return header != null
                && header.length >= 12
                && header[0] == 'R'
                && header[1] == 'I'
                && header[2] == 'F'
                && header[3] == 'F'
                && header[8] == 'W'
                && header[9] == 'E'
                && header[10] == 'B'
                && header[11] == 'P';
    }
}
