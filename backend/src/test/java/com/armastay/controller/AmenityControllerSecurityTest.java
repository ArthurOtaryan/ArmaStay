package com.armastay.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.amenities.AmenityCatalog;
import com.armastay.config.ChatRateLimitFilter;
import com.armastay.config.RequestIdFilter;
import com.armastay.dto.Response;
import com.armastay.dto.RoomDTO;
import com.armastay.entity.User;
import com.armastay.events.EventProtectionService;
import com.armastay.pricing.PriceSuggestionService;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.security.JWTAuthFilter;
import com.armastay.security.JsonAuthEntryPoint;
import com.armastay.security.SecurityConfig;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.service.interfaces.ILandlordRoomService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** AMN-2: only the listing's host edits its amenities; bad codes are rejected before anything is saved. */
@WebMvcTest(
        controllers = LandlordRoomController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                SecurityConfig.class, JWTAuthFilter.class, RequestIdFilter.class, ChatRateLimitFilter.class
        })
)
@AutoConfigureMockMvc
@Import({AmenityControllerSecurityTest.TestSecurityConfig.class, AmenityCatalog.class})
class AmenityControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ILandlordRoomService landlordRoomService;
    @MockBean
    private AuthenticatedUserResolver authenticatedUserResolver;
    @MockBean
    private IBookingService bookingService;
    @MockBean
    private EventProtectionService eventProtectionService;
    @MockBean
    private PriceSuggestionService priceSuggestionService;
    @MockBean
    private UserDetailsService userDetailsService;

    private static User host(long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    private static Response reply(int code) {
        Response response = new Response();
        response.setStatusCode(code);
        response.setMessage(code == 200 ? "successful" : "Room Not Found");
        if (code == 200) {
            RoomDTO room = new RoomDTO();
            room.setId(7L);
            response.setRoom(room);
        }
        return response;
    }

    @Test
    @WithAnonymousUser
    void anonymousCannotEditAmenities() throws Exception {
        mockMvc.perform(put("/landlord/rooms/7/amenities").contentType(MediaType.APPLICATION_JSON).content("{\"amenities\":\"WIFI\"}"))
                .andExpect(status().isUnauthorized());
        verify(landlordRoomService, never()).setAmenities(any(), anyLong(), any());
    }

    @Test
    @WithMockUser(username = "guest@example.com", authorities = "USER")
    void aGuestIsForbidden() throws Exception {
        mockMvc.perform(put("/landlord/rooms/7/amenities").contentType(MediaType.APPLICATION_JSON).content("{\"amenities\":\"WIFI\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "host@example.com", authorities = "LANDLORD")
    void hostSetsAmenitiesOfOwnListingOnly() throws Exception {
        User host = host(5L);
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(host);
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("WIFI", "100");
        expected.put("PARKING", "FREE");
        when(landlordRoomService.setAmenities(host, 7L, expected)).thenReturn(reply(200));
        when(landlordRoomService.setAmenities(eq(host), eq(9L), any())).thenReturn(reply(404));

        mockMvc.perform(put("/landlord/rooms/7/amenities").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amenities\":\"parking:free,WIFI:100\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/landlord/rooms/9/amenities").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amenities\":\"WIFI\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "host@example.com", authorities = "LANDLORD")
    void unknownCodeOrBadDetailIs400AndNothingIsSaved() throws Exception {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(host(5L));

        mockMvc.perform(put("/landlord/rooms/7/amenities").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amenities\":\"HELIPAD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Unknown amenity: HELIPAD"));
        mockMvc.perform(multipart(HttpMethod.PUT, "/landlord/rooms/7").param("amenities", "PARKING:MAYBE"))
                .andExpect(status().isBadRequest());
        verify(landlordRoomService, never()).setAmenities(any(), anyLong(), any());
        verify(landlordRoomService, never()).updateRoom(any(), anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any());
    }

    @Test
    @WithMockUser(username = "host@example.com", authorities = "LANDLORD")
    void listingEditWithAmenitiesStoresThemAfterTheEdit() throws Exception {
        User host = host(5L);
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(host);
        when(landlordRoomService.updateRoom(eq(host), eq(7L), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any())).thenReturn(reply(200));
        when(landlordRoomService.setAmenities(host, 7L, java.util.Collections.singletonMap("KITCHEN", null))).thenReturn(reply(200));

        mockMvc.perform(multipart(HttpMethod.PUT, "/landlord/rooms/7").param("hotelName", "Loft").param("amenities", "KITCHEN"))
                .andExpect(status().isOk());
        verify(landlordRoomService).setAmenities(host, 7L, java.util.Collections.singletonMap("KITCHEN", null));
    }

    @TestConfiguration
    @EnableWebSecurity
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        JsonAuthEntryPoint jsonAuthEntryPoint(ObjectMapper objectMapper) {
            return new JsonAuthEntryPoint(objectMapper);
        }

        @Bean
        SecurityFilterChain testSecurityFilterChain(HttpSecurity http, JsonAuthEntryPoint jsonAuthEntryPoint) throws Exception {
            http.csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/landlord/**").hasAuthority("LANDLORD")
                            .anyRequest().authenticated())
                    .anonymous(AbstractHttpConfigurer::disable)
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(jsonAuthEntryPoint))
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
            return http.build();
        }
    }
}
