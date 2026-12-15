package com.armastay.ai.tools;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** EVP-2: room links found around an event carry it, so the booking form can link the stay to it. */
class EventRoomLinksTest {

    @Test
    void roomLinksGetTheEventAndOtherLinksStayAsTheyAre() {
        String reply = "1. Lake House\n   Open: [Open](/room-details-book/12)\n2. Loft [Open](/room-details-book/7) see (/rooms)";
        assertEquals("1. Lake House\n   Open: [Open](/room-details-book/12?event=5)\n2. Loft [Open](/room-details-book/7?event=5) see (/rooms)",
                DirectSearchFastPath.withEventLinks(reply, 5L));
        assertEquals(reply, DirectSearchFastPath.withEventLinks(reply, null));
    }
}
