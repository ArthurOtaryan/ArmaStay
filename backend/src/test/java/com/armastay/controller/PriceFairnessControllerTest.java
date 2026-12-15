package com.armastay.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.config.ChatRateLimitFilter;
import com.armastay.config.RequestIdFilter;
import com.armastay.pricing.PriceFairnessService;
import com.armastay.security.JWTAuthFilter;
import com.armastay.security.JsonAuthEntryPoint;
import com.armastay.security.SecurityConfig;
import com.armastay.service.interfaces.IPriceFairnessService;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** PRC-2: public price traffic light endpoints (rules mirror the two permitAll lines in SecurityConfig). */
@WebMvcTest(
        controllers = PriceFairnessController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                SecurityConfig.class, JWTAuthFilter.class, RequestIdFilter.class, ChatRateLimitFilter.class
        })
)
@AutoConfigureMockMvc
@Import(PriceFairnessControllerTest.TestSecurityConfig.class)
class PriceFairnessControllerTest {

    private static final LocalDate IN = LocalDate.now().plusDays(10);
    private static final LocalDate OUT = IN.plusDays(2);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private IPriceFairnessService service;

    @MockBean
    private UserDetailsService userDetailsService;

    @BeforeEach
    void enabled() {
        when(service.isEnabled()).thenReturn(true);
    }

    @Test
    @WithAnonymousUser
    void anyoneGetsTheFullAnswerForOneListing() throws Exception {
        PriceFairnessService.PriceFairness answer = new PriceFairnessService.PriceFairness(PriceFairnessService.Color.YELLOW, true,
                new BigDecimal("125.00"), new BigDecimal("250.00"), new BigDecimal("125"), 0, null, 0.25,
                List.of(new PriceFairnessService.Reason("ABOVE_MARKET", "На 25% дороже похожих объявлений в этом городе (сравнили с 5).", Map.of())),
                List.of(), List.of(), null);
        when(service.evaluate(7L, IN, OUT, 2, "ru")).thenReturn(Optional.of(answer));

        mockMvc.perform(get("/rooms/7/price-fairness").param("checkIn", IN.toString()).param("checkOut", OUT.toString())
                        .param("adults", "2").param("lang", "ru"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.color").value("YELLOW"))
                .andExpect(jsonPath("$.data.reasons[0].text").value("На 25% дороже похожих объявлений в этом городе (сравнили с 5)."));
    }

    @Test
    @WithAnonymousUser
    void badDatesAre400AMissingListingIs404AndOffIs204() throws Exception {
        when(service.evaluate(eq(7L), eq(IN), eq(IN), any(), any())).thenThrow(new IllegalArgumentException("Give checkIn and checkOut"));
        when(service.evaluate(eq(8L), any(), any(), any(), any())).thenReturn(Optional.empty());

        mockMvc.perform(get("/rooms/7/price-fairness").param("checkIn", IN.toString()).param("checkOut", IN.toString()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/rooms/7/price-fairness").param("checkIn", "tomorrow").param("checkOut", OUT.toString()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/rooms/8/price-fairness").param("checkIn", IN.toString()).param("checkOut", OUT.toString()))
                .andExpect(status().isNotFound());

        when(service.isEnabled()).thenReturn(false);
        mockMvc.perform(get("/rooms/8/price-fairness").param("checkIn", IN.toString()).param("checkOut", OUT.toString()))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithAnonymousUser
    void batchGivesColoursForTheCardsInOneCall() throws Exception {
        Map<Long, PriceFairnessService.Light> lights = new LinkedHashMap<>();
        lights.put(1L, new PriceFairnessService.Light(1L, PriceFairnessService.Color.GREEN, true, 2, List.of()));
        lights.put(2L, new PriceFairnessService.Light(2L, null, false, null, List.of()));
        when(service.batch(List.of(1L, 2L, 3L), IN, OUT, 2)).thenReturn(lights);
        when(service.batch(anyList(), eq(IN), eq(IN), any())).thenThrow(new IllegalArgumentException("Give 1-30 room ids"));

        mockMvc.perform(post("/rooms/price-fairness/batch").contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(Map.of("checkIn", IN.toString(), "checkOut", OUT.toString(),
                                "adults", 2, "roomIds", List.of(1, 2, 3)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].color").value("GREEN"))
                .andExpect(jsonPath("$.data[1].enoughData").value(false));
        mockMvc.perform(post("/rooms/price-fairness/batch").contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(Map.of("checkIn", IN.toString(), "checkOut", IN.toString(),
                                "roomIds", List.of(1)))))
                .andExpect(status().isBadRequest());
    }

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {

        @Bean
        JsonAuthEntryPoint jsonAuthEntryPoint(ObjectMapper objectMapper) {
            return new JsonAuthEntryPoint(objectMapper);
        }

        @Bean
        SecurityFilterChain testSecurityFilterChain(HttpSecurity http, JsonAuthEntryPoint jsonAuthEntryPoint) throws Exception {
            http.csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers(HttpMethod.GET, "/rooms/{id}/price-fairness").permitAll()
                            .requestMatchers(HttpMethod.POST, "/rooms/price-fairness/batch").permitAll()
                            .anyRequest().authenticated())
                    .anonymous(AbstractHttpConfigurer::disable)
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(jsonAuthEntryPoint));
            return http.build();
        }
    }
}
