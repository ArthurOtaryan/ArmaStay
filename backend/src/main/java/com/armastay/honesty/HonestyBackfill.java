package com.armastay.honesty;

import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.repository.RoomRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Computes honesty for every approved listing in the background (existing listings and the demo seed).
 * With a free provider tier this takes long, so it runs async; the admin reads progress from {@link #status()}.
 */
@Component
public class HonestyBackfill {

    private static final Logger log = LoggerFactory.getLogger(HonestyBackfill.class);

    private final RoomRepository roomRepository;
    private final HonestyReportService reportService;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicReference<Map<String, Object>> status = new AtomicReference<>(Map.of("state", "idle"));

    public HonestyBackfill(RoomRepository roomRepository, HonestyReportService reportService, Clock clock) {
        this.roomRepository = roomRepository;
        this.reportService = reportService;
        this.clock = clock;
    }

    /** False when a run is already going (nothing new is started). */
    public boolean tryStart() {
        return running.compareAndSet(false, true);
    }

    @Async
    public void run(long delayMs) {
        List<Long> rooms = roomRepository.findByModerationStatus(RoomModerationStatus.APPROVED, Sort.by("id")).stream()
                .map(Room::getId)
                .toList();
        process(rooms, delayMs);
    }

    /** Same as {@link #run} for the given listings only (the dev demo seed); call {@link #tryStart()} first. */
    @Async
    public void runFor(List<Long> rooms, long delayMs) {
        process(List.copyOf(rooms), delayMs);
    }

    private void process(List<Long> rooms, long delayMs) {
        int done = 0;
        int withReport = 0;
        try {
            update("running", rooms.size(), done, withReport);
            for (Long roomId : rooms) {
                if (reportService.recompute(roomId, delayMs).isPresent()) {
                    withReport++;
                }
                done++;
                update("running", rooms.size(), done, withReport);
            }
            update("finished", rooms.size(), done, withReport);
        } catch (RuntimeException exception) {
            log.warn("Honesty backfill stopped: {}", exception.getMessage());
            update("failed: " + exception.getMessage(), rooms.size(), done, withReport);
        } finally {
            running.set(false);
        }
    }

    public Map<String, Object> status() {
        return status.get();
    }

    private void update(String state, int total, int done, int withReport) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("state", state);
        value.put("listings", total);
        value.put("done", done);
        value.put("withReport", withReport);
        value.put("updatedAt", LocalDateTime.now(clock).toString());
        status.set(value);
    }
}
