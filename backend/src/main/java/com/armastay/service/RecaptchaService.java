package com.armastay.service;

import com.armastay.config.RecaptchaConfig;
import com.armastay.exception.RecaptchaException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

@Service
public class RecaptchaService {

    static final String RECAPTCHA_VERIFY_URL = "https://www.google.com/recaptcha/api/siteverify";
    
    @Autowired
    private RecaptchaConfig recaptchaConfig;
    
    @Autowired
    private RestTemplate restTemplate;
    
    public boolean verifyRecaptcha(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        
        MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
        map.add("secret", recaptchaConfig.getSecretKey());
        map.add("response", token);
        
        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(map, headers);
        
        try {
            RecaptchaResponse response = restTemplate.postForObject(
                RECAPTCHA_VERIFY_URL,
                request,
                RecaptchaResponse.class
            );
            
            if (response == null || !response.isSuccess()) {
                return false;
            }
            java.util.List<String> allowed = recaptchaConfig.getAllowedHostnames();
            // A token solved on another site is still "success"; pin it to our own host.
            return allowed == null || allowed.isEmpty()
                    || (response.getHostname() != null && allowed.contains(response.getHostname()));
        } catch (Exception e) {
            throw new RecaptchaException("Failed to verify reCAPTCHA", e);
        }
    }
    
    static class RecaptchaResponse {
        boolean success;
        private String challenge_ts;
        private String hostname;
        private double score;
        private String action;
        
        public boolean isSuccess() {
            return success;
        }

        public void setSuccess(boolean success) {
            this.success = success;
        }

        public String getHostname() {
            return hostname;
        }

        public void setHostname(String hostname) {
            this.hostname = hostname;
        }
    }
} 