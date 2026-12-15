package com.armastay.events;

import java.util.List;

/** A public site that announces events. Implementations must respect its robots.txt and terms. */
public interface EventSource {

    String name();

    List<RawEventPage> fetch();

    /** Visible text of one page and where it came from. */
    record RawEventPage(String url, String text) {
    }
}
