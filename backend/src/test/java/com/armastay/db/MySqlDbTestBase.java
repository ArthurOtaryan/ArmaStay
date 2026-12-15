package com.armastay.db;

import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import com.armastay.entity.User;
import com.armastay.payment.StripePaymentProvider;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import com.armastay.service.EmailService;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;

/**
 * Tests against a real MySQL database. Off unless IT_DB_URL is set, so a plain
 * {@code mvnw test} on a machine without MySQL still passes.
 *
 * <pre>
 * IT_DB_URL=jdbc:mysql://localhost:3306/hotel_booking_it
 * IT_DB_USERNAME=root
 * IT_DB_PASSWORD=...
 * </pre>
 *
 * The named database is dropped and recreated once per test run, then Flyway builds it from V1.
 * Never point IT_DB_URL at a database with data you want to keep.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        // Dummy secrets: keep real values from backend/.env out of the tests.
        "JWT_SECRET=db-test-secret-db-test-secret-db-test-secret",
        "STRIPE_SECRET_KEY=sk_test_db_tests_never_call_stripe",
        "STRIPE_PUBLIC_KEY=pk_test_db_tests",
        "STRIPE_WEBHOOK_SECRET=",
        "CLOUDINARY_CLOUD_NAME=db-tests",
        "CLOUDINARY_API_KEY=db-tests",
        "CLOUDINARY_API_SECRET=db-tests",
        "MAIL_USERNAME=db-tests@example.com",
        "MAIL_PASSWORD=db-tests",
        "RECAPTCHA_SECRET_KEY=db-tests",
        "RECAPTCHA_SITE_KEY=db-tests",
        "AI_OPENAI_API_KEY=db-tests",
        "APP_ADMIN_EMAIL=db-tests-admin@example.com",
        "APP_ADMIN_PASSWORD=db-tests-admin",
        // backend/.env says SPRING_PROFILES_ACTIVE=dev, which would also run the demo seeder here.
        "SPRING_PROFILES_ACTIVE=it",
        "spring.profiles.active=it",
        "spring.flyway.baseline-on-migrate=false"
})
@ActiveProfiles("it")
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
public abstract class MySqlDbTestBase {

    private static boolean databaseRecreated;

    /** StripeService needs the concrete class; this mock also serves every PaymentProvider injection. */
    @MockBean
    protected StripePaymentProvider paymentProvider;

    @MockBean
    protected EmailService emailService;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected RoomRepository roomRepository;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        recreateDatabaseOnce();
        registry.add("spring.datasource.url", () -> env("IT_DB_URL"));
        registry.add("spring.datasource.username", () -> env("IT_DB_USERNAME"));
        registry.add("spring.datasource.password", () -> env("IT_DB_PASSWORD"));
    }

    private static synchronized void recreateDatabaseOnce() {
        if (databaseRecreated) {
            return;
        }
        String url = env("IT_DB_URL");
        int slash = url.lastIndexOf('/');
        int query = url.indexOf('?', slash);
        String database = query < 0 ? url.substring(slash + 1) : url.substring(slash + 1, query);
        if (!database.matches("[A-Za-z0-9_]+") || !database.endsWith("_it")) {
            throw new IllegalStateException("IT_DB_URL must name a throwaway database such as hotel_booking_it, got: " + database);
        }
        try (Connection connection = DriverManager.getConnection(url.substring(0, slash + 1), env("IT_DB_USERNAME"), env("IT_DB_PASSWORD"));
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + database);
            statement.execute("CREATE DATABASE " + database + " CHARACTER SET utf8mb4");
        } catch (Exception exception) {
            throw new IllegalStateException("Could not recreate " + database, exception);
        }
        databaseRecreated = true;
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null ? "" : value;
    }

    protected User guest(String label) {
        User user = new User();
        user.setEmail(label + "-" + UUID.randomUUID() + "@example.com");
        user.setFirstName("Test");
        user.setLastName(label);
        user.setCountryCode("+374");
        user.setPhoneNumber("77123456");
        user.setFullPhoneNumber("+37477123456");
        user.setPassword("$2a$10$abcdefghijklmnopqrstuuJ9n1oS7V4kZcV8m4zv0X3cJp3H1y6u2");
        user.setRole("USER");
        return userRepository.save(user);
    }

    protected Room listing(String city, PropertyKind kind, String roomType, String price, double lat, double lon) {
        Room room = new Room();
        room.setCity(city);
        room.setPropertyKind(kind);
        room.setRoomType(roomType);
        room.setRoomPrice(new BigDecimal(price));
        room.setHotelName(city + " " + roomType);
        room.setMaxAdults(2);
        room.setMaxChildren(1);
        room.setMaxCapacity(3);
        room.setApartmentRooms(1);
        room.setLatitude(lat);
        room.setLongitude(lon);
        room.setModerationStatus(RoomModerationStatus.APPROVED);
        return roomRepository.save(room);
    }
}
