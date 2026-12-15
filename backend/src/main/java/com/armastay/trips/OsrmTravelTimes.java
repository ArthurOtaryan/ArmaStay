package com.armastay.trips;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.support.CityGeoCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Real road driving times from an OSRM server (trips.osrm-url, e.g. https://router.project-osrm.org): one "table"
 * request for the towns guests sleep in, kept in memory. Any failure (no network, timeout, odd answer) falls back to
 * the estimate, logged once — a suggestion never fails because of the router.
 */
public class OsrmTravelTimes implements TravelTimes {

    private static final Logger log = LoggerFactory.getLogger(OsrmTravelTimes.class);

    private final String baseUrl;
    private final CityGeoCatalog towns;
    private final List<String> tableTowns;
    private final TravelTimes fallback;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final Map<String, Double> hours = new ConcurrentHashMap<>();
    private volatile boolean tried;

    public OsrmTravelTimes(String baseUrl, CityGeoCatalog towns, List<String> tableTowns, TravelTimes fallback) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.towns = towns;
        this.tableTowns = List.copyOf(tableTowns);
        this.fallback = fallback;
    }

    @Override
    public double hours(String fromTown, String toTown) {
        if (fromTown.equals(toTown)) {
            return 0;
        }
        if (!tried) {
            load();
        }
        Double known = hours.get(fromTown + "|" + toTown);
        return known != null ? known : fallback.hours(fromTown, toTown);
    }

    private synchronized void load() {
        if (tried) {
            return;
        }
        tried = true;
        try {
            String coordinates = tableTowns.stream()
                    .map(name -> towns.findProfile(name).orElseThrow())
                    .map(town -> String.format(Locale.ROOT, "%.5f,%.5f", town.longitude(), town.latitude()))
                    .collect(Collectors.joining(";"));
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/table/v1/driving/" + coordinates + "?annotations=duration"))
                    .timeout(Duration.ofSeconds(6)).GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode durations = new ObjectMapper().readTree(response.body()).path("durations");
            if (response.statusCode() != 200 || !durations.isArray() || durations.size() != tableTowns.size()) {
                throw new IllegalStateException("unexpected answer " + response.statusCode());
            }
            for (int i = 0; i < tableTowns.size(); i++) {
                for (int j = 0; j < tableTowns.size(); j++) {
                    JsonNode seconds = durations.get(i).get(j);
                    if (seconds != null && seconds.isNumber()) {
                        hours.put(tableTowns.get(i) + "|" + tableTowns.get(j), seconds.asDouble() / 3600.0);
                    }
                }
            }
            log.info("Trip suggestions use OSRM road times for {} towns", tableTowns.size());
        } catch (Exception exception) {
            log.warn("OSRM road times unavailable ({}), trip suggestions use the distance estimate", exception.getMessage());
        }
    }
}
