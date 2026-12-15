package com.armastay.events;

import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;

/**
 * Downloads one public web page with an honest User-Agent and a timeout, and returns its text.
 * Only http(s) on public addresses, so an admin-pasted URL cannot reach the server's own network.
 */
@Component
public class PageFetcher {

    private final String userAgent;
    private final int timeoutMs;

    public PageFetcher(
            @Value("${events.fetch.user-agent:ArmaStay-EventCollector/1.0 (university thesis project)}") String userAgent,
            @Value("${events.fetch.timeout-ms:15000}") int timeoutMs
    ) {
        this.userAgent = userAgent;
        this.timeoutMs = timeoutMs;
    }

    public Document document(String url) throws IOException {
        requirePublicHttp(url);
        Connection connection = Jsoup.connect(url)
                .userAgent(userAgent)
                .timeout(timeoutMs)
                .maxBodySize(3 * 1024 * 1024)
                .followRedirects(true);
        return connection.get();
    }

    /** og:title (where listing sites put the date) followed by the visible body text. */
    public static String text(Document document) {
        String ogTitle = document.select("meta[property=og:title]").attr("content");
        String body = document.body() == null ? "" : document.body().text();
        return (ogTitle.isBlank() ? document.title() : ogTitle) + "\n" + body;
    }

    static void requirePublicHttp(String url) throws IOException {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Not a valid URL");
        }
        if (uri.getHost() == null || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) {
            throw new IOException("Only http(s) URLs can be fetched");
        }
        for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
            if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                    || address.isAnyLocalAddress()) {
                throw new IOException("Private addresses cannot be fetched");
            }
        }
    }
}
