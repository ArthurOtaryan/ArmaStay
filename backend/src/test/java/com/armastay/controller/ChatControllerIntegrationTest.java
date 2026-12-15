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
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.Executor;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
@Import(ChatControllerIntegrationTest.TestSecurityConfig.class)
class ChatControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IChatService chatService;

    @MockBean(name = "chatReplyExecutor")
    private Executor chatReplyExecutor;

    @MockBean
    private UserDetailsService userDetailsService;

    @Test
    @WithMockUser(username = "user-a@example.com", authorities = "USER")
    void getConversation_returns404WhenOwnedByAnotherUser() throws Exception {
        Response response = new Response();
        response.setStatusCode(404);
        response.setMessage("Conversation not found");
        when(chatService.getConversation("user-a@example.com", 99L)).thenReturn(response);

        mockMvc.perform(get("/chat/conversations/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404))
                .andExpect(jsonPath("$.message").value("Conversation not found"));

        verify(chatService).getConversation("user-a@example.com", 99L);
    }

    @Test
    @WithMockUser(username = "user-a@example.com", authorities = "USER")
    void getMessages_returns404WhenOwnedByAnotherUser() throws Exception {
        Response response = new Response();
        response.setStatusCode(404);
        response.setMessage("Conversation not found");
        when(chatService.getMessages("user-a@example.com", 99L, null, null)).thenReturn(response);

        mockMvc.perform(get("/chat/conversations/99/messages"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Conversation not found"));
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
