package com.armastay.ai.tools;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoomChatLinkAppenderTest {

    @Test
    void pagePath_buildsRoomDetailsRoute() {
        assertEquals("/room-details-book/12", RoomChatLinkAppender.pagePath(12L));
        assertNull(RoomChatLinkAppender.pagePath(null));
    }

    @Test
    void appendMissingLinks_addsMarkdownLinksFromToolJson() {
        String json = "{\"toolName\":\"search_rooms\",\"data\":["
                + "{\"id\":12,\"pagePath\":\"/room-details-book/12\"},"
                + "{\"id\":15,\"pagePath\":\"/room-details-book/15\"}"
                + "]}";

        String result = RoomChatLinkAppender.appendMissingLinks("Deluxe in Yerevan", List.of(json));

        assertTrue(result.contains("[Open room](/room-details-book/12)"));
        assertTrue(result.contains("[Open room](/room-details-book/15)"));
    }

    @Test
    void appendMissingLinks_skipsPathsAlreadyInTheAnswer() {
        String json = "{\"data\":{\"id\":12,\"pagePath\":\"/room-details-book/12\"}}";
        String answer = "See [Open room](/room-details-book/12)";

        String result = RoomChatLinkAppender.appendMissingLinks(answer, List.of(json));

        assertEquals(answer, result);
    }
}
