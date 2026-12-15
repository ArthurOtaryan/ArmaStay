package com.armastay.honesty;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Text rules shared by the honesty validators: a model quote counts only if it is a substring of the source
 * after the same normalisation (case, whitespace, quote marks, ё/е, Armenian "եւ"), and the hashes that decide
 * whether a description or review must be read again.
 */
public final class HonestyText {

    private HonestyText() {
    }

    /** Lower case, one space between words, unified quotes and dashes; null becomes "". */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replace("եւ", "և")
                .replaceAll("[«»“”„\"]", "\"")
                .replaceAll("[’‘`]", "'")
                .replaceAll("[–—]", "-")
                .replace(' ', ' ')
                .replaceAll("\\s+", " ")
                .trim();
    }

    /** True when {@code quote} (normalised, not blank) appears in {@code source} (normalised). */
    public static boolean isQuoteOf(String quote, String source) {
        String needle = normalize(quote);
        return !needle.isEmpty() && normalize(source).contains(needle);
    }

    /** SHA-256 of the trimmed text, hex, 64 characters. */
    public static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((text == null ? "" : text.trim()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
