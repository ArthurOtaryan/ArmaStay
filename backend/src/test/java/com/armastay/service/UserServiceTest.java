package com.armastay.service;

import com.armastay.dto.LoginRequest;
import com.armastay.dto.Response;
import com.armastay.dto.UserDTO;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.entity.BookingStatus;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.CloudinaryService;
import com.armastay.service.CloudinaryUploadResult;
import com.armastay.service.implementations.UserService;
import com.armastay.utils.JWTUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JWTUtils jwtUtils;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private CloudinaryService cloudinaryService;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private com.armastay.config.AuthAttemptLimiter authAttemptLimiter;

    @InjectMocks
    private UserService userService;

    private User testUser;
    private LoginRequest loginRequest;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("test@example.com");
        testUser.setPassword("password123");
        testUser.setFirstName("John");
        testUser.setLastName("Doe");
        testUser.setCountryCode("+374");
        testUser.setPhoneNumber("12345678");
        testUser.setRole("USER");
        testUser.updateFullPhoneNumber();

        loginRequest = new LoginRequest();
        loginRequest.setEmail("test@example.com");
        loginRequest.setPassword("password123");
    }

    @Test
    void testRegister_Success() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(eq("password123"))).thenReturn("encodedPassword");
        when(userRepository.save(any(User.class))).thenReturn(testUser);

        Response response = userService.register(testUser);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("User registered successfully", response.getMessage());
        assertNotNull(response.getUser());
        assertEquals(testUser.getEmail(), response.getUser().getEmail());

        verify(userRepository).findByEmail(testUser.getEmail());
        verify(passwordEncoder).encode("password123");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void testRegister_RejectsAdminRole() {
        testUser.setRole("ADMIN");

        Response response = userService.register(testUser);

        assertEquals(400, response.getStatusCode());
        assertEquals("Invalid role", response.getMessage());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void testRegister_AllowsLandlord() {
        testUser.setRole("landlord");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(eq("password123"))).thenReturn("encodedPassword");
        when(userRepository.save(any(User.class))).thenReturn(testUser);

        Response response = userService.register(testUser);

        assertEquals(200, response.getStatusCode());
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals("LANDLORD", captor.getValue().getRole());
    }

    @Test
    void testRegister_EmailAlreadyExists() {
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));

        Response response = userService.register(testUser);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertTrue(response.getMessage().contains("already registered"));

        verify(userRepository).findByEmail(testUser.getEmail());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void testLogin_Success() {
        // Arrange
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));
        when(jwtUtils.generateToken(any(User.class), anyList())).thenReturn("testToken");
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(testUser, null));

        // Act
        Response response = userService.login(loginRequest);

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertEquals("testToken", response.getToken());
        assertEquals(testUser.getRole(), response.getRole());
        assertEquals("1 day", response.getExpirationTime());
        
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        verify(userRepository).findByEmail(loginRequest.getEmail());
        verify(jwtUtils).generateToken(eq(testUser), eq(List.of("USER")));
    }

    @Test
    void testLogin_LandlordAsGuest() {
        testUser.setRole("LANDLORD");
        loginRequest.setLoginAs("USER");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));
        when(jwtUtils.generateToken(any(User.class), anyList())).thenReturn("guestToken");
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(testUser, null));

        Response response = userService.login(loginRequest);

        assertEquals(200, response.getStatusCode());
        assertEquals("USER", response.getRole());
        verify(jwtUtils).generateToken(eq(testUser), eq(List.of("USER")));
    }

    @Test
    void testLogin_GuestCannotSignInAsHost() {
        loginRequest.setLoginAs("LANDLORD");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(testUser));
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(testUser, null));

        Response response = userService.login(loginRequest);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().contains("no Host account"));
        verify(jwtUtils, never()).generateToken(any(User.class), anyList());
    }

    @Test
    void testRegister_UpgradesGuestToHost() {
        User existing = new User();
        existing.setId(1L);
        existing.setEmail("test@example.com");
        existing.setPassword("encodedPassword");
        existing.setRole("USER");
        existing.setFirstName("John");
        existing.setLastName("Doe");

        testUser.setRole("LANDLORD");
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.of(existing));
        when(passwordEncoder.matches("password123", "encodedPassword")).thenReturn(true);
        when(userRepository.save(any(User.class))).thenReturn(existing);

        Response response = userService.register(testUser);

        assertEquals(200, response.getStatusCode());
        assertTrue(response.getMessage().contains("Host access added"));
        assertEquals("LANDLORD", existing.getRole());
        verify(userRepository).save(existing);
    }

    @Test
    void testLogin_UserNotFound() {
        // Arrange
        when(userRepository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken(testUser, null));

        // Act
        Response response = userService.login(loginRequest);

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertTrue(response.getMessage().contains("Not found"));
        
        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        verify(userRepository).findByEmail(loginRequest.getEmail());
        verify(jwtUtils, never()).generateToken(any(User.class), anyList());
    }

    @Test
    void testGetAllUsers_Success() {
        // Arrange
        List<User> userList = Arrays.asList(testUser);
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(userList));

        // Act
        Response response = userService.getAllUsers();

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getUserList());
        assertEquals(1, response.getUserList().size());
        
        verify(userRepository).findAll(any(Pageable.class));
    }

    @Test
    void testGetUserById_Success() {
        // Arrange
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));

        // Act
        Response response = userService.getUserById("1");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("successful", response.getMessage());
        assertNotNull(response.getUser());
        assertEquals(testUser.getEmail(), response.getUser().getEmail());
        
        verify(userRepository).findById(1L);
    }

    @Test
    void testGetUserById_UserNotFound() {
        // Arrange
        when(userRepository.findById(anyLong())).thenReturn(Optional.empty());

        // Act
        Response response = userService.getUserById("1");

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertTrue(response.getMessage().contains("Not Found"));
        
        verify(userRepository).findById(1L);
    }

    @Test
    void testDeleteUser_Success() {
        // Arrange
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        doNothing().when(userRepository).delete(any(User.class));

        // Act
        Response response = userService.deleteUser("1");

        // Assert
        assertNotNull(response);
        assertEquals(200, response.getStatusCode());
        assertEquals("User deleted successfully", response.getMessage());
        
        verify(userRepository).findById(1L);
        verify(userRepository).delete(testUser);
    }

    @Test
    void testDeleteUser_RefusesUserWithActiveBookings() {
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(testUser));
        when(bookingRepository.existsByUserIdAndStatusNotAndCheckOutDateAfter(
                eq(testUser.getId()), eq(BookingStatus.CANCELLED), any()))
                .thenReturn(true);

        Response response = userService.deleteUser("1");

        assertEquals(409, response.getStatusCode());
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void testDeleteUser_UserNotFound() {
        // Arrange
        when(userRepository.findById(anyLong())).thenReturn(Optional.empty());

        // Act
        Response response = userService.deleteUser("1");

        // Assert
        assertNotNull(response);
        assertEquals(404, response.getStatusCode());
        assertTrue(response.getMessage().contains("Not Found"));
        
        verify(userRepository).findById(1L);
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void testExistsByEmail() {
        // Arrange
        when(userRepository.existsByEmail(anyString())).thenReturn(true);

        // Act
        boolean exists = userService.existsByEmail("test@example.com");

        // Assert
        assertTrue(exists);
        verify(userRepository).existsByEmail("test@example.com");
    }

    @Test
    void testUploadProfilePhoto_Success() {
        MockMultipartFile photo = new MockMultipartFile(
                "photo", "face.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9});
        when(userRepository.findByEmail("test@example.com")).thenReturn(Optional.of(testUser));
        when(cloudinaryService.uploadImageDetailed(photo))
                .thenReturn(new CloudinaryUploadResult("https://cdn.example/avatar.jpg", "pid-1"));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Response response = userService.uploadProfilePhoto("test@example.com", photo);

        assertEquals(200, response.getStatusCode());
        assertEquals("https://cdn.example/avatar.jpg", response.getUser().getProfilePhotoUrl());
        verify(userRepository).save(testUser);
        verify(cloudinaryService).deleteImage(null);
    }

    @Test
    void getMyInfo_HostSignedInAsGuest_ReturnsUserSessionRole() {
        testUser.setRole("LANDLORD");
        when(userRepository.findByEmail("host@example.com")).thenReturn(Optional.of(testUser));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "host@example.com",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("USER"))
                )
        );
        try {
            Response response = userService.getMyInfo("host@example.com");
            assertEquals(200, response.getStatusCode());
            assertEquals("USER", response.getUser().getRole());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void getMyInfo_WithoutSecurityContext_KeepsAccountRole() {
        testUser.setRole("LANDLORD");
        when(userRepository.findByEmail("host@example.com")).thenReturn(Optional.of(testUser));

        Response response = userService.getMyInfo("host@example.com");

        assertEquals(200, response.getStatusCode());
        assertEquals("LANDLORD", response.getUser().getRole());
    }

    @Test
    void testLogin_FailuresAreCountedPerEmailAndIp() {
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new org.springframework.security.authentication.BadCredentialsException("bad"));

        Response response = userService.login(loginRequest, "198.51.100.9");

        assertEquals(401, response.getStatusCode());
        String accountKey = "login:" + loginRequest.getEmail().trim().toLowerCase() + "|198.51.100.9";
        verify(authAttemptLimiter).record(eq(accountKey), any());
        verify(authAttemptLimiter).record(eq("login-ip:198.51.100.9"), any());
        verify(authAttemptLimiter, never()).record(eq("login:" + loginRequest.getEmail().trim().toLowerCase()), any());
    }

    @Test
    void testLogin_BlockedIpGetsTooManyRequests() {
        lenient().when(authAttemptLimiter.isBlocked(anyString(), anyInt(), any())).thenReturn(false);
        when(authAttemptLimiter.isBlocked(eq("login-ip:198.51.100.9"), anyInt(), any())).thenReturn(true);

        Response response = userService.login(loginRequest, "198.51.100.9");

        assertEquals(429, response.getStatusCode());
        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void testRegister_RejectsShortPassword() {
        testUser.setId(null);
        testUser.setPassword("short7!");

        Response response = userService.register(testUser);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().contains("at least 8"));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void testRegister_RejectsMalformedEmail() {
        testUser.setId(null);
        testUser.setEmail("not-an-email");
        testUser.setPassword("longenough1");

        Response response = userService.register(testUser);

        assertEquals(400, response.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }
}
