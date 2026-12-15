package com.armastay.trips;

import java.util.EnumSet;
import java.util.Set;

/** What a guest likes in a trip; the tags of {@link TripPlace}. */
public enum TripInterest {
    NATURE, MONASTERY, WINE, LAKE, MOUNTAINS, SKI, SPA, CITY, HISTORY, FOOD;

    /** Interests the "nature" variant leans on. */
    public static final Set<TripInterest> NATURE_SIDE = EnumSet.of(NATURE, LAKE, MOUNTAINS, SKI, SPA);
    /** Interests the "culture" variant leans on. */
    public static final Set<TripInterest> CULTURE_SIDE = EnumSet.of(MONASTERY, HISTORY, CITY, FOOD, WINE);
}
