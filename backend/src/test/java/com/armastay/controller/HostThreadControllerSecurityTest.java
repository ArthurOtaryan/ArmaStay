package com.armastay.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.config.ChatRateLimitFilter;
import com.armastay.config.RequestIdFilter;
import com.armastay.dto.Response;
import com.armastay.security.JWTAuthFilter;
import com.armastay.security.JsonAuthEntryPoint;
import com.armastay.security.SecurityConfig;
import com.armastay.service.interfaces.IHostThreadService;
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

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = HostThreadController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                SecurityConfig.class,
                JWTAuthFilter.class,
                RequestIdFilter.class,
                ChatRateLimitFilter.class
        })
)
@AutoConfigureMockMvc
@Import(HostThreadControllerSecurityTest.TestSecurityConfig.class)
class HostThreadControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IHostThreadService hostThreadService;

    @MockBean
    private UserDetailsService userDetailsService;

    @Test
    @WithAnonymousUser
    void unauthenticatedList_returns401() throws Exception {
        mockMvc.perform(get("/host-threads"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.statusCode").value(401))
                .andExpect(jsonPath("$.message").value("Please log in again"));
    }

    @Test
    @WithAnonymousUser
    void unauthenticatedSend_returns401() throws Exception {
        mockMvc.perform(post("/host-threads/1/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Hello\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "guest@example.com", authorities = "USER")
    void guestCanListAndOpenRoomThread() throws Exception {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        when(hostThreadService.list("guest@example.com")).thenReturn(response);
        when(hostThreadService.openForRoom("guest@example.com", 8L)).thenReturn(response);

        mockMvc.perform(get("/host-threads"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200));
        mockMvc.perform(post("/host-threads/rooms/8"))
                .andExpect(status().isOk());

        verify(hostThreadService).list("guest@example.com");
        verify(hostThreadService).openForRoom("guest@example.com", 8L);
    }

    @Test
    @WithMockUser(username = "host@example.com", authorities = "LANDLORD")
    void landlordCanListButCannotStartThread() throws Exception {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        when(hostThreadService.list("host@example.com")).thenReturn(response);

        mockMvc.perform(get("/host-threads")).andExpect(status().isOk());
        mockMvc.perform(post("/host-threads/rooms/8")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@example.com", authorities = "ADMIN")
    void adminCannotOpenHostThreads() throws Exception {
        mockMvc.perform(get("/host-threads")).andExpect(status().isForbidden());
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
                            .requestMatchers("/host-threads/**").authenticated()
                            .anyRequest().permitAll())
                    .anonymous(AbstractHttpConfigurer::disable)
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(jsonAuthEntryPoint))
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
            return http.build();
        }
    }
}
