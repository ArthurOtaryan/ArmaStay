package com.armastay.service.hostchat;

import com.armastay.entity.HostThread;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.HostThreadRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.security.UserRoles;
import org.springframework.stereotype.Component;

@Component
public class HostThreadAccess {

    public static final String THREAD_NOT_FOUND = "Thread not found";

    private final RoomRepository roomRepository;
    private final HostThreadRepository hostThreadRepository;

    public HostThreadAccess(RoomRepository roomRepository, HostThreadRepository hostThreadRepository) {
        this.roomRepository = roomRepository;
        this.hostThreadRepository = hostThreadRepository;
    }

    public void requireGuestSession() {
        if (!UserRoles.USER.equals(UserRoles.currentSessionRole())) {
            throw new OurException("Only a guest can start this conversation", 403);
        }
    }

    public Room requireMessageableRoom(Long roomId, User guest) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new OurException("Room Not Found", 404));
        if (room.getModerationStatus() != RoomModerationStatus.APPROVED) {
            throw new OurException("Room Not Found", 404);
        }
        User owner = room.getOwner();
        if (owner == null || owner.getId() == null) {
            throw new OurException("This listing has no host", 400);
        }
        if (owner.getId().equals(guest.getId())) {
            throw new OurException("You cannot message your own listing", 400);
        }
        return room;
    }

    public HostThread requireParticipant(Long threadId, User user) {
        HostThread thread = hostThreadRepository.findWithPartiesById(threadId)
                .orElseThrow(() -> new OurException(THREAD_NOT_FOUND, 404));
        if (!isParticipant(thread, user)) {
            throw new OurException(THREAD_NOT_FOUND, 404);
        }
        return thread;
    }

    public boolean isGuestInbox() {
        return UserRoles.USER.equals(UserRoles.currentSessionRole());
    }

    public boolean isHostInbox() {
        return UserRoles.LANDLORD.equals(UserRoles.currentSessionRole());
    }

    public void requireInboxRole() {
        if (!isGuestInbox() && !isHostInbox()) {
            throw new OurException(THREAD_NOT_FOUND, 404);
        }
    }

    private boolean isParticipant(HostThread thread, User user) {
        if (user == null || user.getId() == null || thread.getGuest() == null || thread.getHost() == null) {
            return false;
        }
        if (isGuestInbox()) {
            return user.getId().equals(thread.getGuest().getId());
        }
        if (isHostInbox()) {
            return user.getId().equals(thread.getHost().getId());
        }
        return false;
    }
}
