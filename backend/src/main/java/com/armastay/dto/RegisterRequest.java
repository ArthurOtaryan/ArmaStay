package com.armastay.dto;

import com.armastay.entity.User;
import lombok.Data;

/**
 * Fields the registration form already sends. Id is not accepted, so a client
 * cannot overwrite an existing account.
 */
@Data
public class RegisterRequest {

    private String email;
    private String password;
    private String firstName;
    private String lastName;
    private String countryCode;
    private String phoneNumber;
    private String role;
    private String captchaToken;

    public User toNewUser() {
        User user = new User();
        user.setEmail(email);
        user.setPassword(password);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setCountryCode(countryCode);
        user.setPhoneNumber(phoneNumber);
        user.setRole(role);
        user.setCaptchaToken(captchaToken);
        return user;
    }
}
