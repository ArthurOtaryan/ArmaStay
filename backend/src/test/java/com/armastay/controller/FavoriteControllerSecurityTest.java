package com.armastay.controller;

import com.armastay.dto.Response;
import com.armastay.entity.User;
import com.armastay.exception.OurException;
import com.armastay.security.AuthenticatedUserResolver;
import com.armastay.service.interfaces.IFavoriteService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** FAV-2: every call uses the signed-in user and nothing else. */
class FavoriteControllerSecurityTest {

    private final IFavoriteService service = mock(IFavoriteService.class);
    private final AuthenticatedUserResolver users = mock(AuthenticatedUserResolver.class);
    private final FavoriteController controller = new FavoriteController(service, users);

    @Test
    void withoutASignInNothingReachesTheService() {
        when(users.requireCurrentUser()).thenThrow(new OurException("Unauthorized", 401));
        assertThrows(OurException.class, () -> controller.list("en"));
        assertThrows(OurException.class, () -> controller.add(1L));
        assertThrows(OurException.class, () -> controller.remove(1L));
        assertThrows(OurException.class, () -> controller.removeEntry(1L));
        assertThrows(OurException.class, () -> controller.note(1L, new FavoriteController.NoteRequest("x")));
        verifyNoInteractions(service);
    }

    @Test
    void theStatusOfTheServiceIsTheStatusOfTheAnswer() {
        User user = new User();
        user.setId(7L);
        when(users.requireCurrentUser()).thenReturn(user);
        when(service.add(user, 5L)).thenReturn(new Response(404, "Room Not Found"));
        when(service.updateNote(user, 5L, "n")).thenReturn(new Response(200, "successful"));
        assertEquals(404, controller.add(5L).getStatusCode().value());
        assertEquals(200, controller.note(5L, new FavoriteController.NoteRequest("n")).getStatusCode().value());
        verify(service).updateNote(user, 5L, "n");
    }
}
