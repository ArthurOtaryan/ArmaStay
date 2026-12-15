package com.armastay.security;

import com.armastay.config.ChatRateLimitFilter;
import com.armastay.config.RequestIdFilter;
import com.armastay.service.CustomUserDetailsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private CustomUserDetailsService customUserDetailsService;
    @Autowired
    private JWTAuthFilter jwtAuthFilter;
    @Autowired
    private RequestIdFilter requestIdFilter;
    @Autowired
    private ChatRateLimitFilter chatRateLimitFilter;
    @Autowired
    private JsonAuthEntryPoint jsonAuthEntryPoint;
    @Autowired
    private JsonAccessDeniedHandler jsonAccessDeniedHandler;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity
            .csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            .authorizeHttpRequests(request -> request
                // SSE finishes on an ASYNC dispatch after the request thread already cleared the login.
                // Authorize only the original request; the chat handler already checked the user.
                .shouldFilterAllDispatcherTypes(false)
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/auth/**").permitAll()
                .requestMatchers("/rooms/all").permitAll()
                .requestMatchers("/rooms/types").permitAll()
                .requestMatchers("/rooms/cities").permitAll()
                .requestMatchers("/rooms/geo-catalog").permitAll()
                .requestMatchers(HttpMethod.GET, "/rooms/amenities").permitAll()
                .requestMatchers("/rooms/search").permitAll()
                .requestMatchers("/rooms/room-by-id/{id}").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/demand").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/nightly-prices").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/review-summary").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/honesty").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/price-fairness").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/rooms/{id}/linkable-events").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/rooms/price-fairness/batch").permitAll()
                .requestMatchers("/rooms/all-available-rooms").permitAll()
                .requestMatchers("/rooms/available-rooms-by-date-and-type").permitAll()
                .requestMatchers("/bookings/get-by-confirmation-code/**").permitAll()
                .requestMatchers("/reviews/room/**").permitAll()
                .requestMatchers("/api/stripe/webhook").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/routes/plan").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/routes/demo").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/trips/suggest").permitAll()
                // Served only when springdoc is enabled (dev profile); otherwise these paths 404.
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/rooms/add").hasAuthority("ADMIN")
                .requestMatchers("/rooms/update/{id}").hasAuthority("ADMIN")
                .requestMatchers("/rooms/delete/{id}").hasAuthority("ADMIN")
                .requestMatchers("/landlord/**").hasAuthority("LANDLORD")
                .requestMatchers("/admin/**").hasAuthority("ADMIN")
                .anyRequest().authenticated())
            .anonymous(AbstractHttpConfigurer::disable)
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint(jsonAuthEntryPoint)
                .accessDeniedHandler(jsonAccessDeniedHandler))
            .sessionManagement(manager -> manager.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authenticationProvider(authenticationProvider())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(requestIdFilter, JWTAuthFilter.class)
            .addFilterAfter(chatRateLimitFilter, JWTAuthFilter.class);

        return httpSecurity.build();
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider daoAuthenticationProvider = new DaoAuthenticationProvider();
        daoAuthenticationProvider.setUserDetailsService(customUserDetailsService);
        daoAuthenticationProvider.setPasswordEncoder(passwordEncoder());
        return daoAuthenticationProvider;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
