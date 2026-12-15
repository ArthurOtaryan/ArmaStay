package com.armastay.controller;


import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.security.UserRoles;
import com.armastay.service.interfaces.IUserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/users")
public class UserController {


    @Autowired
    private IUserService userService;
    @Autowired
    private AuthenticatedUserResolver authenticatedUserResolver;


    @GetMapping("/all")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Response> getAllUsers(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        Response response = userService.getAllUsers(page, size);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/get-by-id/{userId}")
    public ResponseEntity<Response> getUserById(@PathVariable("userId") String userId) {
        ResponseEntity<Response> denied = denyUnlessSelfOrAdmin(userId);
        if (denied != null) {
            return denied;
        }
        Response response = userService.getUserById(userId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/delete/{userId}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Response> deleteUSer(@PathVariable("userId") String userId) {
        Response response = userService.deleteUser(userId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/delete-my-profile")
    public ResponseEntity<Response> deleteMyProfile() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication.getName();
        Response response = userService.deleteMyProfile(email);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/get-logged-in-profile-info")
    public ResponseEntity<Response> getLoggedInUserProfile() {

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication.getName();
        Response response = userService.getMyInfo(email);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/upload-profile-photo")
    public ResponseEntity<Response> uploadProfilePhoto(@RequestParam("photo") MultipartFile photo) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String email = authentication.getName();
        Response response = userService.uploadProfilePhoto(email, photo);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/get-user-bookings/{userId}")
    public ResponseEntity<Response> getUserBookingHistory(@PathVariable("userId") String userId) {
        ResponseEntity<Response> denied = denyUnlessSelfOrAdmin(userId);
        if (denied != null) {
            return denied;
        }
        Response response = userService.getUserBookingHistory(userId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    private ResponseEntity<Response> denyUnlessSelfOrAdmin(String userId) {
        try {
            User currentUser = authenticatedUserResolver.requireCurrentUser();
            Long targetId;
            try {
                targetId = Long.valueOf(userId);
            } catch (NumberFormatException e) {
                Response response = new Response();
                response.setStatusCode(400);
                response.setMessage("Invalid user id");
                return ResponseEntity.status(400).body(response);
            }
            if (!UserRoles.isSelfOrAdmin(currentUser.getId(), targetId)) {
                Response response = new Response();
                response.setStatusCode(403);
                response.setMessage("You can only access your own profile");
                return ResponseEntity.status(403).body(response);
            }
            return null;
        } catch (OurException e) {
            Response response = new Response();
            response.setStatusCode(401);
            response.setMessage(e.getMessage());
            return ResponseEntity.status(401).body(response);
        }
    }


}
