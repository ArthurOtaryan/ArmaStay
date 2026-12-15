package com.armastay.ai.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueryLanguageTest {

    @Test
    void detectArmenianScript() {
        assertEquals(QueryLanguage.HY, QueryLanguage.detect("Սևանի մոտ տուն գտիր"));
    }

    @Test
    void detectRussianScript() {
        assertEquals(QueryLanguage.RU, QueryLanguage.detect("Найди дом рядом с Севаном"));
    }

    @Test
    void detectEnglishLatin() {
        assertEquals(QueryLanguage.EN, QueryLanguage.detect("Find a house near Sevan"));
    }
}
