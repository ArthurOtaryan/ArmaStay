package com.armastay.service.implementations;

import com.armastay.config.AuthAttemptLimiter;
import com.armastay.dto.LoginRequest;
import com.armastay.dto.Response;
import com.armastay.dto.UserDTO;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.UserRepository;
import com.armastay.security.UserRoles;
import com.armastay.service.CloudinaryService;
import com.armastay.service.CloudinaryUploadResult;
import com.armastay.service.EmailService;
import com.armastay.service.interfaces.IUserService;
import com.armastay.utils.ImageFiles;
import com.armastay.utils.JWTUtils;
import com.armastay.utils.ListPage;
import com.armastay.utils.Utils;
import com.armastay.utils.LogPrivacy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

@Service
public class UserService implements IUserService {
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JWTUtils jwtUtils;
    @Autowired
    private AuthenticationManager authenticationManager;
    @Autowired
    private EmailService emailService;
    @Autowired
    private CloudinaryService cloudinaryService;
    @Autowired(required = false)
    private AuthAttemptLimiter authAttemptLimiter;

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private static final Duration LOGIN_WINDOW = Duration.ofHours(1);
    private static final int MAX_LOGIN_FAILURES = 5;
    private static final int MAX_LOGIN_FAILURES_PER_IP = 30;
    static final String REGISTER_IF_NEW = "If this email is new, the account is ready. If you already registered, sign in with your existing password.";
    private static final int MIN_PASSWORD_LENGTH = 8;
    /** Shape check only (one @, a dot in the domain, no spaces); delivery is what really proves it. */
    private static final java.util.regex.Pattern EMAIL_SHAPE =
            java.util.regex.Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$");

    @Override
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    public Response register(User user) {
        Response response = new Response();
        try {
            user.setId(null);
            log.info("Starting user registration process for email: {}", LogPrivacy.maskEmail(user.getEmail()));
            
            // Basic validation
            if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                throw new OurException("Email is required");
            }
            if (!EMAIL_SHAPE.matcher(user.getEmail().trim()).matches()) {
                throw new OurException("Enter a valid email address");
            }
            if (user.getPassword() == null || user.getPassword().length() < MIN_PASSWORD_LENGTH) {
                throw new OurException("Password must be at least 8 characters");
            }
            if (user.getFirstName() == null || user.getFirstName().trim().isEmpty()) {
                throw new OurException("First name is required");
            }
            if (user.getLastName() == null || user.getLastName().trim().isEmpty()) {
                throw new OurException("Last name is required");
            }
            if (user.getCountryCode() == null || user.getCountryCode().trim().isEmpty()) {
                throw new OurException("Country code is required");
            }
            if (user.getPhoneNumber() == null || user.getPhoneNumber().trim().isEmpty()) {
                throw new OurException("Phone number is required");
            }

            // Trim values
            user.setEmail(user.getEmail().trim());
            user.setFirstName(user.getFirstName().trim());
            user.setLastName(user.getLastName().trim());
            user.setCountryCode(user.getCountryCode().trim());
            user.setPhoneNumber(user.getPhoneNumber().trim());

            if (user.getRole() == null || user.getRole().isBlank()) {
                log.info("Setting default role 'USER' for new registration");
                user.setRole(UserRoles.USER);
            } else {
                String requestedRole = user.getRole().trim().toUpperCase();
                if (!UserRoles.isAllowedSelfRegistrationRole(requestedRole)) {
                    throw new OurException("Invalid role");
                }
                user.setRole(requestedRole);
                log.info("User registered with role: {}", user.getRole());
            }

            log.info("Checking if email already exists: {}", LogPrivacy.maskEmail(user.getEmail()));
            var existingAccount = userRepository.findByEmail(user.getEmail());
            if (existingAccount.isPresent()) {
                Response upgraded = tryAddHostAccess(existingAccount.get(), user);
                if (upgraded != null) {
                    return upgraded;
                }
                response.setStatusCode(200);
                response.setMessage(REGISTER_IF_NEW);
                return response;
            }

            // Validate phone number length based on country code
            String countryCode = user.getCountryCode();
            String phoneNumber = user.getPhoneNumber();
            
            log.info("Validating phone number for country code: {}", countryCode);
            if (!countryCode.startsWith("+")) {
                throw new OurException("Country code must start with +");
            }

            if (!phoneNumber.matches("\\d+")) {
                throw new OurException("Phone number must contain only digits");
            }
            if ("+374".equals(countryCode) && phoneNumber.length() != 8) {
                throw new OurException(phoneNumber.length() > 8
                        ? "An Armenian number is 8 digits. You entered more."
                        : "An Armenian number is exactly 8 digits. You entered fewer.");
            }

            // Set full phone number
            user.setFullPhoneNumber(countryCode + phoneNumber);
            
            // Validate phone number length
            if (user.getFullPhoneNumber().length() < 8 || user.getFullPhoneNumber().length() > 15) {
                throw new OurException("Invalid phone number length");
            }

            // Encode password
            user.setPassword(passwordEncoder.encode(user.getPassword()));
            
            // Save user
            User savedUser = userRepository.save(user);
            
            try {
                // Send welcome email
                emailService.sendWelcomeEmail(savedUser);
            } catch (Exception e) {
                log.error("Failed to send welcome email: {}", e.getMessage());
                // Continue with registration even if email fails
            }
            
            response.setStatusCode(200);
            response.setMessage("User registered successfully");
            response.setUser(Utils.mapUserEntityToUserDTO(savedUser));
            
        } catch (OurException e) {
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error during user registration", e);
            response.setStatusCode(500);
            response.setMessage("Error registering user");
        }
        return response;
    }

    @Override
    public Response login(LoginRequest loginRequest) {
        return login(loginRequest, null);
    }

    @Override
    public Response login(LoginRequest loginRequest, String clientIp) {
        Response response = new Response();

        try {
            String email = loginRequest.getEmail();
            log.info("Attempting login for user: {}", LogPrivacy.maskEmail(email));
            if (tooManyLoginFailures(email, clientIp)) {
                throw new OurException("Too many login attempts. Try again later.", 429);
            }
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, loginRequest.getPassword()));
            clearLoginFailures(email, clientIp);
            var user = userRepository.findByEmail(email).orElseThrow(() -> new OurException("user Not found"));
            log.info("User authenticated successfully: {}, role: {}", LogPrivacy.maskEmail(user.getEmail()), user.getRole());

            String sessionRole;
            try {
                sessionRole = UserRoles.resolveSessionRole(user.getRole(), loginRequest.getLoginAs());
            } catch (IllegalArgumentException e) {
                throw new OurException(e.getMessage());
            }

            var token = jwtUtils.generateToken(user, List.of(sessionRole));
            response.setStatusCode(200);
            response.setToken(token);
            response.setRole(sessionRole);
            response.setExpirationTime("1 day");
            response.setMessage("successful");

        } catch (OurException e) {
            log.error("Login failed: {}", e.getMessage());
            int status = e.getStatusCode();
            if ("user Not found".equals(e.getMessage())) {
                status = 404;
            } else if (status == 404) {
                status = 400;
            }
            response.setStatusCode(status);
            response.setMessage(e.getMessage());

        } catch (AuthenticationException e) {
            recordLoginFailure(loginRequest.getEmail(), clientIp);
            log.error("Login failed");
            response.setStatusCode(401);
            response.setMessage("Invalid email or password");
        } catch (Exception e) {
            log.error("Login failed with unexpected error", e);
            response.setStatusCode(500);
            response.setMessage("Error Occurred During User Login");
        }
        return response;
    }

    @Override
    public Response logout(String email) {
        Response response = new Response();
        try {
            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new OurException("user Not found"));
            user.setTokenVersion(user.getTokenVersion() + 1);
            userRepository.save(user);
            response.setStatusCode(200);
            response.setMessage("logged out");
        } catch (OurException e) {
            response.setStatusCode(401);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Logout failed", e);
            response.setStatusCode(500);
            response.setMessage("Error Occurred During User Logout");
        }
        return response;
    }

    @Override
    public Response getAllUsers() {
        return getAllUsers(null, null);
    }

    @Override
    public Response getAllUsers(Integer page, Integer size) {

        Response response = new Response();
        try {
            Page<User> userPage = userRepository.findAll(ListPage.of(page, size));
            List<UserDTO> userDTOList = Utils.mapUserListEntityToUserListDTO(userPage.getContent());
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setUserList(userDTOList);
            response.setTotalCount(userPage.getTotalElements());

        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error getting all users");
        }
        return response;
    }

    @Override
    public Response getUserBookingHistory(String userId) {

        Response response = new Response();


        try {
            User user = userRepository.findByIdWithBookings(Long.valueOf(userId))
                    .orElseThrow(() -> new OurException("User Not Found"));
            UserDTO userDTO = Utils.mapUserEntityToUserDTOPlusUserBookingsAndRoom(user);
            applyCurrentSessionRole(userDTO);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setUser(userDTO);

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());

        } catch (Exception e) {

            response.setStatusCode(500);
            response.setMessage("Error getting all users");
        }
        return response;
    }

    @Override
    public Response deleteUser(String userId) {
        Response response = new Response();
        try {
            User user = userRepository.findById(Long.parseLong(userId))
                    .orElseThrow(() -> new OurException("User Not Found"));
            // User.bookings cascades on delete: do not erase paid upcoming stays.
            if (bookingRepository.existsByUserIdAndStatusNotAndCheckOutDateAfter(
                    user.getId(),
                    BookingStatus.CANCELLED,
                    java.time.LocalDate.now())) {
                response.setStatusCode(409);
                response.setMessage("Cannot delete user with active bookings");
                return response;
            }
            cloudinaryService.deleteImage(user.getProfilePhotoPublicId());
            userRepository.delete(user);
            response.setStatusCode(200);
            response.setMessage("User deleted successfully");
        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error deleting user");
        }
        return response;
    }

    @Override
    public Response deleteMyProfile(String email) {
        Response response = new Response();
        try {
            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new OurException("User not found"));

            if (bookingRepository.existsByUserIdAndStatusNotAndCheckOutDateAfter(
                    user.getId(),
                    BookingStatus.CANCELLED,
                    java.time.LocalDate.now())) {
                throw new OurException("Cannot delete profile with active bookings");
            }

            cloudinaryService.deleteImage(user.getProfilePhotoPublicId());
            userRepository.delete(user);
            response.setStatusCode(200);
            response.setMessage("Profile deleted successfully");
        } catch (OurException e) {
            response.setStatusCode(400);
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setMessage("Error deleting profile");
        }
        return response;
    }

    @Override
    public Response getUserById(String userId) {

        Response response = new Response();

        try {
            User user = userRepository.findById(Long.valueOf(userId)).orElseThrow(() -> new OurException("User Not Found"));
            UserDTO userDTO = Utils.mapUserEntityToUserDTO(user);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setUser(userDTO);

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());

        } catch (Exception e) {

            response.setStatusCode(500);
            response.setMessage("Error getting all users");
        }
        return response;
    }

    @Override
    public Response getMyInfo(String email) {

        Response response = new Response();

        try {
            User user = userRepository.findByEmail(email).orElseThrow(() -> new OurException("User Not Found"));
            UserDTO userDTO = Utils.mapUserEntityToUserDTO(user);
            applyCurrentSessionRole(userDTO);
            response.setStatusCode(200);
            response.setMessage("successful");
            response.setUser(userDTO);

        } catch (OurException e) {
            response.setStatusCode(404);
            response.setMessage(e.getMessage());

        } catch (Exception e) {

            response.setStatusCode(500);
            response.setMessage("Error getting all users");
        }
        return response;
    }

    @Override
    public Response uploadProfilePhoto(String email, MultipartFile photo) {
        Response response = new Response();
        try {
            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new OurException("User Not Found"));
            validateProfilePhoto(photo);
            CloudinaryUploadResult uploaded = cloudinaryService.uploadImageDetailed(photo);
            String previousPublicId = user.getProfilePhotoPublicId();
            user.setProfilePhotoUrl(uploaded.url());
            user.setProfilePhotoPublicId(uploaded.publicId());
            User saved = userRepository.save(user);
            cloudinaryService.deleteImage(previousPublicId);
            response.setStatusCode(200);
            response.setMessage("Profile photo updated");
            UserDTO photoUser = Utils.mapUserEntityToUserDTO(saved);
            applyCurrentSessionRole(photoUser);
            response.setUser(photoUser);
        } catch (OurException e) {
            response.setStatusCode(404);
            if ("Only JPEG, PNG and WebP images are allowed".equals(e.getMessage())
                    || "Photo is required".equals(e.getMessage())) {
                response.setStatusCode(400);
            }
            response.setMessage(e.getMessage());
        } catch (Exception e) {
            log.error("Error uploading profile photo: {}", e.getMessage());
            response.setStatusCode(500);
            response.setMessage("Error uploading profile photo");
        }
        return response;
    }

    private void applyCurrentSessionRole(UserDTO dto) {
        if (dto == null) {
            return;
        }
        String sessionRole = UserRoles.currentSessionRole();
        if (sessionRole != null) {
            dto.setRole(sessionRole);
        }
    }

    private void validateProfilePhoto(MultipartFile photo) {
        ImageFiles.requireImage(photo);
    }

    /*
     * Failures are counted per (email, IP), so a stranger cannot lock the owner out by
     * typing wrong passwords for their email. A separate per-IP budget stops one address
     * from spraying many accounts.
     */
    private boolean tooManyLoginFailures(String email, String clientIp) {
        if (authAttemptLimiter == null) {
            return false;
        }
        return authAttemptLimiter.isBlocked(loginKey(email, clientIp), MAX_LOGIN_FAILURES, LOGIN_WINDOW)
                || (clientIp != null
                && authAttemptLimiter.isBlocked(ipLoginKey(clientIp), MAX_LOGIN_FAILURES_PER_IP, LOGIN_WINDOW));
    }

    private void recordLoginFailure(String email, String clientIp) {
        if (authAttemptLimiter != null) {
            authAttemptLimiter.record(loginKey(email, clientIp), LOGIN_WINDOW);
            if (clientIp != null) {
                authAttemptLimiter.record(ipLoginKey(clientIp), LOGIN_WINDOW);
            }
        }
    }

    private void clearLoginFailures(String email, String clientIp) {
        if (authAttemptLimiter != null) {
            authAttemptLimiter.clear(loginKey(email, clientIp));
        }
    }

    private static String loginKey(String email, String clientIp) {
        String key = "login:" + (email == null ? "" : email.trim().toLowerCase());
        return clientIp == null ? key : key + "|" + clientIp;
    }

    private static String ipLoginKey(String clientIp) {
        return "login-ip:" + clientIp;
    }

    private Response tryAddHostAccess(User existing, User request) {
        if (!UserRoles.USER.equals(existing.getRole()) || !UserRoles.LANDLORD.equals(request.getRole())) {
            return null;
        }
        if (!passwordEncoder.matches(request.getPassword(), existing.getPassword())) {
            return null;
        }
        existing.setRole(UserRoles.LANDLORD);
        existing.setTokenVersion(existing.getTokenVersion() + 1);
        User saved = userRepository.save(existing);
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("Host access added. Sign in as Host or Guest with the same email.");
        response.setUser(Utils.mapUserEntityToUserDTO(saved));
        return response;
    }
}
