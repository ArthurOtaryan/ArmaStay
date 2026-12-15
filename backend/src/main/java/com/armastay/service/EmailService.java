package com.armastay.service;

import com.armastay.entity.Booking;
import com.armastay.entity.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.armastay.utils.LogPrivacy;

import java.io.UnsupportedEncodingException;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private TemplateEngine templateEngine;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Value("${mail.from.name:ArmaStay}")
    private String fromName;

    // The contact address in every email is the mailbox that sends it (MAIL_USERNAME).
    private Context brandedContext() {
        Context context = new Context();
        context.setVariable("supportEmail", fromEmail);
        context.setVariable("brandName", fromName);
        return context;
    }

    @Async
    public void sendBookingConfirmationEmail(Booking booking) {
        try {
            // Ensure room data is loaded
            if (booking.getRoom() != null) {
                booking.getRoom().getRoomType(); // This will trigger lazy loading
                booking.getRoom().getAddress(); // This will trigger lazy loading
            }

            // Ensure user data is loaded
            if (booking.getUser() != null) {
                booking.getUser().getFirstName(); // This will trigger lazy loading
                booking.getUser().getLastName(); // This will trigger lazy loading
                booking.getUser().getEmail(); // This will trigger lazy loading
            }

            Context context = brandedContext();
            context.setVariable("booking", booking);
            context.setVariable("user", booking.getUser());
            context.setVariable("room", booking.getRoom());

            String emailContent = templateEngine.process("booking-confirmation", context);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            setFrom(helper);
            helper.setTo(booking.getUser().getEmail());
            helper.setSubject("Подтверждение бронирования - ArmaStay");
            helper.setText(emailContent, true);

            mailSender.send(message);
            log.info("Confirmation email sent successfully to: {}", LogPrivacy.maskEmail(booking.getUser().getEmail()));
        } catch (MessagingException e) {
            log.error("Error sending confirmation email", e);
            throw new RuntimeException("Ошибка при отправке email: " + e.getMessage());
        }
    }

    @Async
    public void sendBookingCancellationEmail(Booking booking) {
        try {
            // Ensure room data is loaded
            if (booking.getRoom() != null) {
                booking.getRoom().getRoomType(); // This will trigger lazy loading
                booking.getRoom().getAddress(); // This will trigger lazy loading
            }

            // Ensure user data is loaded
            if (booking.getUser() != null) {
                booking.getUser().getFirstName(); // This will trigger lazy loading
                booking.getUser().getLastName(); // This will trigger lazy loading
                booking.getUser().getEmail(); // This will trigger lazy loading
            }

            Context context = brandedContext();
            context.setVariable("booking", booking);
            context.setVariable("user", booking.getUser());
            context.setVariable("room", booking.getRoom());

            String emailContent = templateEngine.process("booking-cancellation", context);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            setFrom(helper);
            helper.setTo(booking.getUser().getEmail());
            helper.setSubject("Отмена бронирования - ArmaStay");
            helper.setText(emailContent, true);

            mailSender.send(message);
            log.info("Cancellation email sent successfully to: {}", LogPrivacy.maskEmail(booking.getUser().getEmail()));
        } catch (MessagingException e) {
            log.error("Error sending cancellation email", e);
            throw new RuntimeException("Ошибка при отправке email: " + e.getMessage());
        }
    }

    @Async
    public void sendWelcomeEmail(User user) {
        try {
            Context context = brandedContext();
            context.setVariable("user", user);

            String emailContent = templateEngine.process("welcome-email", context);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            setFrom(helper);
            helper.setTo(user.getEmail());
            helper.setSubject("Welcome to ArmaStay");
            helper.setText(emailContent, true);

            mailSender.send(message);
            log.info("Welcome email sent successfully to: {}", LogPrivacy.maskEmail(user.getEmail()));
        } catch (MessagingException e) {
            log.error("Error sending welcome email", e);
            throw new RuntimeException("Error sending welcome email: " + e.getMessage());
        }
    }

    @Async
    public void sendPasswordResetEmail(String email, String resetCode) {
        try {
            Context context = brandedContext();
            context.setVariable("resetCode", resetCode);

            String emailContent = templateEngine.process("password-reset", context);

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            setFrom(helper);
            helper.setTo(email);
            helper.setSubject("Password Reset Code - ArmaStay");
            helper.setText(emailContent, true);

            mailSender.send(message);
            log.info("Password reset email sent successfully to: {}", LogPrivacy.maskEmail(email));
        } catch (MessagingException e) {
            log.error("Error sending password reset email", e);
            throw new RuntimeException("Error sending password reset email: " + e.getMessage());
        }
    }

    @Async
    public void sendLandlordBookingNotification(Booking booking) {
        User owner = booking.getRoom().getOwner();
        Context context = brandedContext();
        context.setVariable("booking", booking);
        context.setVariable("owner", owner);
        context.setVariable("guest", booking.getUser());
        context.setVariable("room", booking.getRoom());
        sendHtmlEmail(
                owner.getEmail(),
                "Ваш объект забронировали",
                "landlord-booking-notification",
                context
        );
    }

    @Async
    public void sendLandlordBookingCancellation(Booking booking) {
        User owner = booking.getRoom().getOwner();
        Context context = brandedContext();
        context.setVariable("booking", booking);
        context.setVariable("owner", owner);
        context.setVariable("guest", booking.getUser());
        context.setVariable("room", booking.getRoom());
        sendHtmlEmail(
                owner.getEmail(),
                "Бронирование вашего объекта отменено",
                "landlord-booking-cancellation",
                context
        );
    }

    /** A new honesty flag the host sees first, with the date guests will see it. */
    @Async
    public void sendHonestyDraftNotice(User owner, com.armastay.entity.Room room,
                                       java.util.List<String> flags, java.time.LocalDate publishAfter) {
        Context context = brandedContext();
        context.setVariable("owner", owner);
        context.setVariable("room", room);
        context.setVariable("flags", flags);
        context.setVariable("publishAfter", publishAfter);
        sendHtmlEmail(owner.getEmail(), "Проверка объявления: гости пишут иначе", "honesty-draft", context);
    }

    /** Event protection (EVP-4/5): a short notice to a guest or host, as a few plain lines. */
    @Async
    public void sendEventProtectionNotice(User to, String subject, java.util.List<String> lines) {
        if (to == null || to.getEmail() == null) {
            return;
        }
        Context context = brandedContext();
        context.setVariable("user", to);
        context.setVariable("lines", lines);
        sendHtmlEmail(to.getEmail(), subject, "event-protection", context);
    }

    /** Saved listings that became cheaper: one email per guest with every drop. */
    @Async
    public void sendPriceDropNotice(User to, java.util.List<String> lines, String favoritesUrl) {
        if (to == null || to.getEmail() == null || lines == null || lines.isEmpty()) {
            return;
        }
        Context context = brandedContext();
        context.setVariable("user", to);
        context.setVariable("lines", lines);
        context.setVariable("favoritesUrl", favoritesUrl);
        sendHtmlEmail(to.getEmail(), "Подешевело жильё из вашего избранного", "price-drop", context);
    }

    private void sendHtmlEmail(String to, String subject, String template, Context context) {
        try {
            String emailContent = templateEngine.process(template, context);
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            setFrom(helper);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(emailContent, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new RuntimeException("Ошибка при отправке email: " + e.getMessage());
        }
    }

    private void setFrom(MimeMessageHelper helper) throws MessagingException {
        try {
            helper.setFrom(new InternetAddress(fromEmail, fromName));
        } catch (UnsupportedEncodingException e) {
            helper.setFrom(fromEmail);
        }
    }
} 