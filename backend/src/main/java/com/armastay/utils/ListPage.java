package com.armastay.utils;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public final class ListPage {

    public static final int DEFAULT_SIZE = 100;
    public static final int MAX_SIZE = 200;

    private ListPage() {
    }

    public static Pageable of(Integer page, Integer size) {
        return of(page, size, "id");
    }

    public static Pageable of(Integer page, Integer size, String sortProperty) {
        int resolvedPage = page == null || page < 0 ? 0 : page;
        int resolvedSize = size == null ? DEFAULT_SIZE : Math.clamp(size, 1, MAX_SIZE);
        return PageRequest.of(resolvedPage, resolvedSize, Sort.by(Sort.Direction.DESC, sortProperty));
    }
}
