package com.armastay.service.interfaces;

import com.armastay.dto.LoginRequest;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import org.springframework.web.multipart.MultipartFile;

public interface IUserService {
    Response register(User user);

    Response login(LoginRequest loginRequest);

    Response login(LoginRequest loginRequest, String clientIp);

    Response logout(String email);

    Response getAllUsers();

    Response getAllUsers(Integer page, Integer size);

    Response getUserBookingHistory(String userId);

    Response deleteUser(String userId);

    Response getUserById(String userId);

    Response getMyInfo(String email);

    boolean existsByEmail(String email);

    Response deleteMyProfile(String email);

    Response uploadProfilePhoto(String email, MultipartFile photo);
}
