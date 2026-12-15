package com.armastay.config.seed;

import com.armastay.entity.Room;
import com.armastay.entity.User;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * How a demo listing looked when its seeder created it; {@link DemoResetService} brings the existing row back to this
 * (PRD-5). The row itself is never deleted: other people's favorites, bookings or messages may point at it.
 *
 * @param template  field values only, never saved
 * @param protection the host's event protection switch
 * @param claim     the stored promise of a listing that needs no model; null otherwise
 * @param needsModel promises come from the model (DemoHonestySeeder), so a changed description needs a new extraction
 * @param amenities ticks to restore; null = leave as they are
 */
record DemoListingState(Room template, boolean protection, StoredClaim claim, boolean needsModel,
                        Map<String, String> amenities, List<ReviewState> reviews) {

    record StoredClaim(String quote, String model) {
    }

    /** @param daysAgo null = keep the date; @param add writes the review (with its stored tags) when it is missing */
    record ReviewState(String guestEmail, String text, Integer daysAgo, BiConsumer<Room, User> add) {
    }

    String name() {
        return template.getHotelName();
    }

    static String guest(int number) {
        return "seed.user%02d@armastay.local".formatted(number);
    }
}
