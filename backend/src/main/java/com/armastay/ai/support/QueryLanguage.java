package com.armastay.ai.support;

/**
 * Script-based language of a guest query. Used so the local agent replies in hy / ru / en.
 */
public enum QueryLanguage {
    HY,
    RU,
    EN;

    public static QueryLanguage detect(String text) {
        if (text == null || text.isBlank()) {
            return EN;
        }
        int hy = 0;
        int ru = 0;
        int latin = 0;
        for (int index = 0; index < text.length(); index++) {
            char letter = text.charAt(index);
            if (letter >= 0x0530 && letter <= 0x058F) {
                hy++;
            } else if (letter >= 0x0400 && letter <= 0x04FF) {
                ru++;
            } else if ((letter >= 'A' && letter <= 'Z') || (letter >= 'a' && letter <= 'z')) {
                latin++;
            }
        }
        if (hy > 0 && hy >= ru && hy >= latin) {
            return HY;
        }
        if (ru > 0 && ru >= latin) {
            return RU;
        }
        return EN;
    }
}
