package com.armastay.service.interfaces;

import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.routes.RouteRequest;

import java.util.List;

/** Booking a whole route as one unit (RTE-4/5). Ownership is checked here: a guest sees only own routes. */
public interface IRouteBookingService {

    /** The guest's chosen variant: the route and one listing per leg, in travel order. */
    /** demoTakeMiddle: dev rollback scene (another demo guest takes the middle stop while the route is held). */
    record BookRequest(RouteRequest request, List<Long> roomIds, Boolean demoTakeMiddle) {
        public BookRequest(RouteRequest request, List<Long> roomIds) {
            this(request, roomIds, null);
        }
    }

    /** Creates the route and holds every leg or none. */
    Response book(User guest, BookRequest body);

    Response myRoutes(User guest);

    Response route(User guest, Long itineraryId);

    /** Releases routes whose hold ran out without payment; returns how many. */
    int expireHolds();
}
