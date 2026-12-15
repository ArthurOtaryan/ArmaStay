package com.armastay;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class ArmaStayApplicationTests {

    @Test
    void applicationEntryPointIsPresent() {
        assertNotNull(ArmaStayApplication.class.getAnnotation(SpringBootApplication.class));
    }
}
