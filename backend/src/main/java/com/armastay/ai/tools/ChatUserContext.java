package com.armastay.ai.tools;

import java.util.Optional;

/**
 * Whose chat turn is running on this thread (FAV-6). AiAgentService sets it after it has checked that the conversation
 * belongs to the signed-in user, and clears it when the turn ends. Tools with personal data read the user from here
 * only: nothing the model writes in the arguments can name another person.
 */
public final class ChatUserContext {

    private static final ThreadLocal<String> EMAIL = new ThreadLocal<>();

    private ChatUserContext() {
    }

    public static void set(String email) {
        EMAIL.set(email);
    }

    public static Optional<String> email() {
        return Optional.ofNullable(EMAIL.get()).filter(email -> !email.isBlank());
    }

    public static void clear() {
        EMAIL.remove();
    }
}
