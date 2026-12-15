package com.armastay.controller;

import com.armastay.config.seed.DemoResetService;
import com.armastay.dto.Response;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** PRD-5: the reset endpoint exists only in dev, only for admins. */
class AdminDemoControllerTest {

    private final DemoResetService service = mock(DemoResetService.class);

    private ApplicationContextRunner runner(String profiles, String enabled) {
        return new ApplicationContextRunner()
                .withInitializer(context -> {
                    context.getEnvironment().setActiveProfiles(profiles.split(","));
                    // As a ready object: a bean definition of the class would be dropped by its own profile rule.
                    context.getBeanFactory().registerSingleton("service", service);
                })
                .withPropertyValues("demo.reset.enabled=" + enabled)
                .withUserConfiguration(AdminDemoController.class);
    }

    @Test
    void existsOnlyInDevWhenSwitchedOn() {
        runner("dev", "true").run(context -> assertEquals(1, context.getBeansOfType(AdminDemoController.class).size()));
        for (String[] off : new String[][]{{"prod", "true"}, {"dev,prod", "true"}, {"it", "true"}, {"dev", "false"}}) {
            runner(off[0], off[1]).run(context -> assertEquals(0, context.getBeansOfType(AdminDemoController.class).size(),
                    off[0] + " " + off[1]));
        }
    }

    /** The service itself is guarded too, not only the endpoint: without its dependencies prod still starts. */
    @Test
    void theServiceIsNotCreatedInProd() {
        new ApplicationContextRunner().withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("demo.reset.enabled=true").withUserConfiguration(DemoResetService.class)
                .run(context -> assertEquals(0, context.getBeansOfType(DemoResetService.class).size()));
    }

    @Test
    void onlyAnAdminMayCallIt() {
        PreAuthorize rule = AdminDemoController.class.getAnnotation(PreAuthorize.class);
        assertNotNull(rule);
        assertEquals("hasAuthority('ADMIN')", rule.value());
    }

    @Test
    void aRefusalIs409AndAResultIsReturnedAsIs() {
        AdminDemoController controller = new AdminDemoController(service);
        DemoResetService.Result result = new DemoResetService.Result(Map.of("bookings", 2), List.of(), List.of(), null, List.of());
        var confirmed = new AdminDemoController.Confirmation("some_db");
        when(service.reset("some_db")).thenReturn(result).thenThrow(new IllegalStateException("already running"));
        assertEquals(result, controller.reset(confirmed).getBody().getData());
        var refused = controller.reset(confirmed);
        assertEquals(409, refused.getStatusCode().value());
        Response body = refused.getBody();
        assertEquals("already running", body.getMessage());
    }

    @Test
    void withoutABodyTheServiceGetsNoNameAndItsRefusalIs400() {
        when(service.reset(null)).thenThrow(new IllegalArgumentException("not confirmed"));
        assertEquals(400, new AdminDemoController(service).reset(null).getStatusCode().value());
        assertEquals(400, new AdminDemoController(service).reset(new AdminDemoController.Confirmation(null)).getStatusCode().value());
    }
}
