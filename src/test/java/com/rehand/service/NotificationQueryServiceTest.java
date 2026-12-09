package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Notification;
import com.rehand.domain.NotificationType;
import com.rehand.domain.User;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.NotificationQueryRepository;

/** Plain JUnit and Mockito: opening notifications. */
class NotificationQueryServiceTest {

    private NotificationQueryRepository repository;
    private NotificationQueryService service;
    private User owner;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationQueryRepository.class);
        service = new NotificationQueryService(repository);
        owner = new User();
        ReflectionTestUtils.setField(owner, "id", 2L);
    }

    @Test
    void openingMarksReadAndReturnsTheLink() {
        Notification n = new Notification(owner, NotificationType.SEARCH_MATCH, "New match", "/listings/1016");
        when(repository.findOwned(9001L, 2L)).thenReturn(Optional.of(n));

        assertThat(service.markRead(2L, 9001L)).isEqualTo("/listings/1016");
        assertThat(n.isRead()).isTrue();
    }

    @Test
    void foreignLinksAreNotFollowed() {
        Notification n = new Notification(owner, NotificationType.ORDER_STATUS, "Text", "https://example.com");
        when(repository.findOwned(1L, 2L)).thenReturn(Optional.of(n));
        assertThat(service.markRead(2L, 1L)).isNull();
    }

    @Test
    void somebodyElsesNotificationIsNotFound() {
        when(repository.findOwned(9001L, 3L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.markRead(3L, 9001L)).isInstanceOf(NotFoundException.class);
    }
}
