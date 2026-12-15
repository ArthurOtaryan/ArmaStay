package com.armastay.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Response {

    private int statusCode;
    private String message;
    private Long totalCount;
    private Object data;

    private String token;
    private String role;
    private String expirationTime;
    private String bookingConfirmationCode;

    private UserDTO user;
    private RoomDTO room;
    private BookingDTO booking;
    private List<UserDTO> userList;
    private List<RoomDTO> roomList;
    private List<BookingDTO> bookingList;
    private ReviewDTO review;
    private List<ReviewDTO> reviewList;
    private ConversationDTO conversation;
    private List<ConversationDTO> conversationList;
    private ChatMessageDTO chatMessage;
    private List<ChatMessageDTO> chatMessageList;
    private HotelDTO hotel;
    private List<HotelDTO> hotelList;
    private HostThreadDTO hostThread;
    private List<HostThreadDTO> hostThreadList;
    private HostThreadMessageDTO hostThreadMessage;
    private List<HostThreadMessageDTO> hostThreadMessageList;
    private Long unreadCount;
    private EventDTO event;
    private List<EventDTO> eventList;

    public Response() {
        this.statusCode = 200;
        this.message = "Success";
    }

    public Response(int statusCode, String message) {
        this.statusCode = statusCode;
        this.message = message;
    }

    public Response(int statusCode, String message, Object data) {
        this.statusCode = statusCode;
        this.message = message;
        this.data = data;
        if (data instanceof UserDTO) this.user = (UserDTO) data;
        else if (data instanceof RoomDTO) this.room = (RoomDTO) data;
        else if (data instanceof BookingDTO) this.booking = (BookingDTO) data;
        else if (data instanceof List) {
            if (!((List<?>) data).isEmpty()) {
                Object firstItem = ((List<?>) data).get(0);
                if (firstItem instanceof UserDTO) this.userList = (List<UserDTO>) data;
                else if (firstItem instanceof RoomDTO) this.roomList = (List<RoomDTO>) data;
                else if (firstItem instanceof BookingDTO) this.bookingList = (List<BookingDTO>) data;
                else if (firstItem instanceof ReviewDTO) this.reviewList = (List<ReviewDTO>) data;
                else if (firstItem instanceof ConversationDTO) this.conversationList = (List<ConversationDTO>) data;
                else if (firstItem instanceof ChatMessageDTO) this.chatMessageList = (List<ChatMessageDTO>) data;
            }
        }
    }

    public void setData(Object data) {
        this.data = data;
        if (data instanceof UserDTO) {
            this.user = (UserDTO) data;
        } else if (data instanceof RoomDTO) {
            this.room = (RoomDTO) data;
        } else if (data instanceof BookingDTO) {
            this.booking = (BookingDTO) data;
        }
    }
}
