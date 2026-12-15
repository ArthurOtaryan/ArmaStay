package com.armastay.config.seed;

import com.armastay.entity.Favorite;
import com.armastay.entity.ListingHonestyAspect;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.favorites.FavoriteChanges;
import com.armastay.favorites.FavoriteTexts;
import com.armastay.honesty.ClaimStatus;
import com.armastay.honesty.HonestyAspect;
import com.armastay.repository.FavoriteRepository;
import com.armastay.repository.ListingHonestyAspectRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DemoFavoritesSeederTest {

    private final FavoriteRepository favorites = mock(FavoriteRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ListingHonestyAspectRepository aspects = mock(ListingHonestyAspectRepository.class);
    private final DemoFavoritesSeeder seeder = new DemoFavoritesSeeder(favorites, rooms, users, aspects, Clock.systemDefaultZone(), true);

    private static Room room(long id, String name, String city, boolean demo) {
        Room room = new Room();
        room.setId(id);
        room.setHotelName(name);
        room.setCity(city);
        room.setDemo(demo);
        room.setRoomPrice(new BigDecimal("47"));
        return room;
    }

    @BeforeEach
    void setUp() {
        User guest = new User();
        guest.setId(5L);
        when(users.findByEmail(DemoFavoritesSeeder.GUEST)).thenReturn(Optional.of(guest));
        when(rooms.findByDemoTrueOrderByIdAsc()).thenReturn(DemoConciergeSeeder.FLATS.stream()
                .map(flat -> room(100 + DemoConciergeSeeder.FLATS.indexOf(flat), flat.name(), "Yerevan", true)).toList());
        when(rooms.findAll()).thenReturn(List.of(room(1, "Dilijan Hotel", "Dilijan", false)));
    }

    @Test
    void fivePlacesWithADropAFlagAConfirmationAndADeletedOne() {
        seeder.seed();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Favorite>> captor = ArgumentCaptor.forClass(List.class);
        verify(favorites).saveAll(captor.capture());
        Map<String, Favorite> byTitle = captor.getValue().stream().collect(Collectors.toMap(Favorite::getSavedTitle, Function.identity()));
        assertThat(byTitle).containsOnlyKeys(DemoFavoritesSeeder.CHEAPER, DemoFavoritesSeeder.FLAGGED,
                DemoFavoritesSeeder.CONFIRMED, DemoFavoritesSeeder.DELETED, "Dilijan Hotel");

        Favorite cheaper = byTitle.get(DemoFavoritesSeeder.CHEAPER);
        assertThat(FavoriteChanges.between(cheaper.getSavedPrice(), cheaper.getSavedAspects(), new BigDecimal("47"), List.of()).priceDrop())
                .isEqualTo(DemoFavoritesSeeder.DROP);
        Favorite flagged = byTitle.get(DemoFavoritesSeeder.FLAGGED);
        assertThat(FavoriteTexts.change(FavoriteChanges.between(null, flagged.getSavedAspects(), null, List.of(new ListingHonestyAspect(
                1L, HonestyAspect.NOISE, ClaimStatus.CONTRADICTED, 1, 3, true))).honesty().get(0), "ru"))
                .isEqualTo("Появился флаг: гости пишут, что шумно");
        assertThat(byTitle.get(DemoFavoritesSeeder.DELETED).getRoomId()).isNull();
        assertThat(captor.getValue()).allSatisfy(favorite -> {
            assertThat(favorite.getNote() == null || favorite.getNote().length() <= 200).isTrue();
            assertThat(favorite.getUserId()).isEqualTo(5L);
        });
    }

    @Test
    void nothingIsAddedTwiceOrWithoutTheDemoListings() {
        when(favorites.countByUserId(5L)).thenReturn(1L);
        seeder.seed();
        when(favorites.countByUserId(5L)).thenReturn(0L);
        when(rooms.findByDemoTrueOrderByIdAsc()).thenReturn(List.of());
        seeder.seed();
        verify(favorites, never()).saveAll(any());
    }
}
