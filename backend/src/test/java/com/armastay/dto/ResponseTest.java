package com.armastay.dto;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResponseTest {

    @Test
    void testDefaultConstructor() {
        Response response = new Response();
        assertEquals(200, response.getStatusCode());
        assertEquals("Success", response.getMessage());
        assertNull(response.getData());
        assertNull(response.getToken());
        assertNull(response.getRole());
        assertNull(response.getExpirationTime());
        assertNull(response.getBookingConfirmationCode());
        assertNull(response.getUser());
        assertNull(response.getRoom());
        assertNull(response.getBooking());
        assertNull(response.getUserList());
        assertNull(response.getRoomList());
        assertNull(response.getBookingList());
        assertNull(response.getReview());
        assertNull(response.getReviewList());
    }

    @Test
    void testConstructorWithStatusAndMessage() {
        Response response = new Response(404, "Not Found");
        assertEquals(404, response.getStatusCode());
        assertEquals("Not Found", response.getMessage());
        assertNull(response.getData());
        assertNull(response.getToken());
        assertNull(response.getRole());
        assertNull(response.getExpirationTime());
        assertNull(response.getBookingConfirmationCode());
        assertNull(response.getUser());
        assertNull(response.getRoom());
        assertNull(response.getBooking());
        assertNull(response.getUserList());
        assertNull(response.getRoomList());
        assertNull(response.getBookingList());
        assertNull(response.getReview());
        assertNull(response.getReviewList());
    }

    @Test
    void testConstructorWithStatusMessageAndData() {
        String testData = "Test data";
        Response response = new Response(200, "Success", testData);
        assertEquals(200, response.getStatusCode());
        assertEquals("Success", response.getMessage());
        assertEquals(testData, response.getData());
        assertNull(response.getToken());
        assertNull(response.getRole());
        assertNull(response.getExpirationTime());
        assertNull(response.getBookingConfirmationCode());
        assertNull(response.getUser());
        assertNull(response.getRoom());
        assertNull(response.getBooking());
        assertNull(response.getUserList());
        assertNull(response.getRoomList());
        assertNull(response.getBookingList());
        assertNull(response.getReview());
        assertNull(response.getReviewList());
    }

    @Test
    void testSettersAndGetters() {
        Response response = new Response();
        response.setStatusCode(404);
        response.setMessage("Not Found");
        response.setData("Error data");
        response.setToken("test-token");
        response.setRole("ADMIN");
        response.setExpirationTime("2024-12-31");
        response.setBookingConfirmationCode("ABC123");

        assertEquals(404, response.getStatusCode());
        assertEquals("Not Found", response.getMessage());
        assertEquals("Error data", response.getData());
        assertEquals("test-token", response.getToken());
        assertEquals("ADMIN", response.getRole());
        assertEquals("2024-12-31", response.getExpirationTime());
        assertEquals("ABC123", response.getBookingConfirmationCode());
    }

    @Test
    void testEqualsAndHashCode() {
        Response response1 = new Response(200, "Success", "Data");
        Response response2 = new Response(200, "Success", "Data");
        Response response3 = new Response(404, "Not Found", "Error");

        assertEquals(response1, response2);
        assertNotEquals(response1, response3);
        assertEquals(response1.hashCode(), response2.hashCode());
        assertNotEquals(response1.hashCode(), response3.hashCode());
    }

    @Test
    void testToString() {
        Response response = new Response(200, "Success", "Data");
        String expected = "Response(statusCode=200, message=Success, totalCount=null, data=Data, " +
                         "token=null, role=null, expirationTime=null, " +
                         "bookingConfirmationCode=null, user=null, room=null, " +
                         "booking=null, userList=null, roomList=null, " +
                         "bookingList=null, review=null, reviewList=null, " +
                         "conversation=null, conversationList=null, chatMessage=null, chatMessageList=null, hotel=null, hotelList=null, " +
                         "hostThread=null, hostThreadList=null, hostThreadMessage=null, hostThreadMessageList=null, unreadCount=null, event=null, eventList=null)";
        assertEquals(expected, response.toString());
    }
} 