package com.armastay.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.config.ChatRateLimitFilter;
import com.armastay.config.RequestIdFilter;
import com.armastay.dto.Response;
import com.armastay.security.JWTAuthFilter;
import com.armastay.security.JsonAuthEntryPoint;
import com.armastay.security.SecurityConfig;
import com.armastay.service.interfaces.IChatService;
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

import java.util.concurrent.Executor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = ChatController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                SecurityConfig.class,
                JWTAuthFilter.class,
                RequestIdFilter.class,
                ChatRateLimitFilter.class
        })
)
@AutoConfigureMockMvc
@Import(ChatControllerSecurityTest.TestSecurityConfig.class)
class ChatControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IChatService chatService;

    @MockBean(name = "chatReplyExecutor")
    private Executor chatReplyExecutor;

    @MockBean
    private UserDetailsService userDetailsService;

    @Test
    @WithAnonymousUser
    void unauthenticatedChatRequest_returns401() throws Exception {
        mockMvc.perform(get("/chat/conversations"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.statusCode").value(401))
                .andExpect(jsonPath("$.message").value("Please log in again"));
    }

    @Test
    @WithAnonymousUser
    void unauthenticatedSendMessage_returns401() throws Exception {
        mockMvc.perform(post("/chat/conversations/1/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Find rooms\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "user@example.com", authorities = "USER")
    void authenticatedUser_canListConversations() throws Exception {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        when(chatService.getUserConversations("user@example.com")).thenReturn(response);

        mockMvc.perform(get("/chat/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200));

        verify(chatService).getUserConversations("user@example.com");
    }

    @Test
    @WithMockUser(username = "user@example.com", authorities = "USER")
    void sendMessage_usesAuthenticatedEmailNotRequestBody() throws Exception {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        when(chatService.sendMessage(eq("user@example.com"), eq(5L), any())).thenReturn(response);

        mockMvc.perform(post("/chat/conversations/5/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Find Deluxe in Yerevan\"}"))
                .andExpect(status().isOk());

        verify(chatService).sendMessage(eq("user@example.com"), eq(5L), any());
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
                            .requestMatchers("/chat/**").authenticated()
                            .anyRequest().permitAll())
                    .anonymous(AbstractHttpConfigurer::disable)
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(jsonAuthEntryPoint))
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
            return http.build();
        }
    }
}
