package com.armastay.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.config.ChatRateLimitFilter;
import com.armastay.config.RequestIdFilter;
import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.honesty.HonestyBackfill;
import com.armastay.honesty.HonestyPreviewService;
import com.armastay.service.interfaces.IHonestyService;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.security.JWTAuthFilter;
import com.armastay.security.JsonAuthEntryPoint;
import com.armastay.security.SecurityConfig;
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

import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HON-6: who may call which honesty endpoint (rules mirror SecurityConfig and the controllers' @PreAuthorize). */
@WebMvcTest(
        controllers = {HonestyController.class, LandlordHonestyController.class, AdminHonestyController.class},
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                SecurityConfig.class, JWTAuthFilter.class, RequestIdFilter.class, ChatRateLimitFilter.class
        })
)
@AutoConfigureMockMvc
@Import(HonestyControllerSecurityTest.TestSecurityConfig.class)
class HonestyControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IHonestyService reportService;

    @MockBean
    private HonestyPreviewService previewService;

    @MockBean
    private HonestyBackfill backfill;

    @MockBean
    private AuthenticatedUserResolver authenticatedUserResolver;

    @MockBean
    private UserDetailsService userDetailsService;

    private static Response ok(Object data) {
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(data);
        return response;
    }

    private static User user(long id) {
        User user = new User();
        user.setId(id);
        return user;
    }

    @Test
    @WithAnonymousUser
    void anyoneReadsThePublishedPartAndGets204WithoutAReport() throws Exception {
        when(reportService.guestView(7L, "ru")).thenReturn(Optional.of(Map.of("confirmed", java.util.List.of("Wi-Fi"))));
        when(reportService.guestView(8L, "ru")).thenReturn(Optional.empty());

        mockMvc.perform(get("/rooms/7/honesty").param("lang", "ru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.confirmed[0]").value("Wi-Fi"));
        mockMvc.perform(get("/rooms/8/honesty").param("lang", "ru")).andExpect(status().isNoContent());
    }

    @Test
    @WithAnonymousUser
    void guestsCannotUseHostOrAdminEndpoints() throws Exception {
        mockMvc.perform(get("/landlord/rooms/7/honesty")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/honesty")).andExpect(status().isUnauthorized());
        verify(reportService, never()).hostView(any(), anyLong(), any());
    }

    @Test
    @WithMockUser(username = "guest@example.com", authorities = "USER")
    void aSignedInGuestIsForbiddenToo() throws Exception {
        mockMvc.perform(get("/landlord/rooms/7/honesty")).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/honesty/7/NOISE/dismiss").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "host@example.com", authorities = "LANDLORD")
    void hostReadsOwnReportAndRepliesButCannotAdmin() throws Exception {
        User host = user(3L);
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(host);
        when(reportService.hostView(host, 7L, "ru")).thenReturn(ok(Map.of("status", "DRAFT_FOR_HOST")));
        Response forbidden = new Response();
        forbidden.setStatusCode(403);
        forbidden.setMessage("This listing is not yours");
        when(reportService.hostView(host, 9L, "ru")).thenReturn(forbidden);
        when(reportService.hostReply(host, 7L, "NOISE", "New windows")).thenReturn(ok(null));

        mockMvc.perform(get("/landlord/rooms/7/honesty").param("lang", "ru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT_FOR_HOST"));
        mockMvc.perform(get("/landlord/rooms/9/honesty").param("lang", "ru")).andExpect(status().isForbidden());
        mockMvc.perform(post("/landlord/rooms/7/honesty/NOISE/reply").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"New windows\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/honesty")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/admin/honesty/7/NOISE/reply")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@example.com", authorities = "ADMIN")
    void adminListsDismissesPreviewsAndStartsOneBackfill() throws Exception {
        when(authenticatedUserResolver.requireCurrentUser()).thenReturn(user(1L));
        when(reportService.adminList(null, null)).thenReturn(ok(java.util.List.of()));
        when(reportService.dismiss(eq(1L), eq(7L), eq("NOISE"), eq("Bar closed"))).thenReturn(ok(null));
        Response unavailable = new Response();
        unavailable.setStatusCode(503);
        unavailable.setMessage("The AI provider is not available, so the text could not be checked");
        when(previewService.preview(eq("Тихая улица"), any(), eq("ru"))).thenReturn(unavailable);
        when(backfill.tryStart()).thenReturn(true, false);
        when(backfill.status()).thenReturn(Map.of("state", "running"));

        mockMvc.perform(get("/admin/honesty")).andExpect(status().isOk());
        mockMvc.perform(post("/admin/honesty/7/NOISE/dismiss").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Bar closed\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/admin/honesty/preview").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Тихая улица\",\"reviews\":[{\"rating\":2,\"text\":\"Шумно\",\"date\":\"2026-10-01\"}],\"lang\":\"ru\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("The AI provider is not available, so the text could not be checked"));
        mockMvc.perform(post("/admin/honesty/backfill").param("delayMs", "13000")).andExpect(status().isAccepted());
        mockMvc.perform(post("/admin/honesty/backfill")).andExpect(status().isConflict());
        mockMvc.perform(get("/admin/honesty/backfill")).andExpect(jsonPath("$.data.state").value("running"));
        verify(backfill).run(13000L);
        when(reportService.removeReply(1L, 7L, "NOISE")).thenReturn(ok(null));
        mockMvc.perform(delete("/admin/honesty/7/NOISE/reply")).andExpect(status().isOk());
        mockMvc.perform(get("/landlord/rooms/7/honesty")).andExpect(status().isForbidden());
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
                            .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/honesty").permitAll()
                            .requestMatchers("/landlord/**").hasAuthority("LANDLORD")
                            .requestMatchers("/admin/**").hasAuthority("ADMIN")
                            .anyRequest().authenticated())
                    .anonymous(AbstractHttpConfigurer::disable)
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(jsonAuthEntryPoint))
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
            return http.build();
        }
    }
}
