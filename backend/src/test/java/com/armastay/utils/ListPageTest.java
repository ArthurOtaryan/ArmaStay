package com.armastay.utils;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ListPageTest {

    @Test
    void defaultsPageAndSize() {
        Pageable pageable = ListPage.of(null, null);
        assertEquals(0, pageable.getPageNumber());
        assertEquals(ListPage.DEFAULT_SIZE, pageable.getPageSize());
    }

    @Test
    void capsSizeAndRejectsNegativePage() {
        Pageable pageable = ListPage.of(-3, 5000);
        assertEquals(0, pageable.getPageNumber());
        assertEquals(ListPage.MAX_SIZE, pageable.getPageSize());
    }
}
