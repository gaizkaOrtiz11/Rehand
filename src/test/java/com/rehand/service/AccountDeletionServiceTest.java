package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.NotificationType;
import com.rehand.domain.Offer;
import com.rehand.domain.OfferStatus;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.domain.Wallet;
import com.rehand.exception.BusinessRuleException;
import com.rehand.repository.UserRepository;
import com.rehand.repository.WalletRepository;

/** The "delete account" rules of {@link AccountDeletionService}, with the database work mocked. */
class AccountDeletionServiceTest {

    private static final long ME = 3L;
    private static final long OTHER = 2L;
    private static final String PASSWORD = "Member1234!";

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UserRepository users;
    private WalletRepository wallets;
    private AccountDeletionQueries queries;
    private NotificationService notifications;
    private FileStorageService files;
    private AccountDeletionService service;

    private User me;
    private User other;
    private Wallet wallet;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        wallets = mock(WalletRepository.class);
        queries = mock(AccountDeletionQueries.class);
        notifications = mock(NotificationService.class);
        files = mock(FileStorageService.class);
        service = new AccountDeletionService(users, wallets, queries, encoder, notifications, files);

        me = user(ME, "mikel_b");
        me.setPasswordHash(encoder.encode(PASSWORD));
        me.setCity("Vilnius");
        me.setBio("Student");
        me.setAvatarPath("avatars/mikel.png");
        other = user(OTHER, "ausra_k");

        wallet = new Wallet(me, new BigDecimal("0.00"));
        when(wallets.findByUserIdForUpdate(ME)).thenReturn(Optional.of(wallet));
        when(queries.lockOwnListings(ME)).thenReturn(List.of());
        when(queries.lockPendingOffers(ME)).thenReturn(List.of());
        when(queries.photoPaths(ME)).thenReturn(List.of());
    }

    private User user(long id, String username) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername(username);
        u.setEmail(username + "@rehand.test");
        u.setRole(Role.MEMBER);
        u.setStatus(UserStatus.ACTIVE);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private Listing listing(long id, User seller, ListingStatus status) {
        Listing l = new Listing();
        ReflectionTestUtils.setField(l, "id", id);
        l.setSeller(seller);
        l.setTitle("Item " + id);
        l.setPrice(new BigDecimal("40.00"));
        l.setStatus(status);
        return l;
    }

    // ------------------------------------------------------------ confirmation

    @Test
    void theCheckboxIsRequired() {
        assertThatThrownBy(() -> service.deleteAccount(ME, PASSWORD, false))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Tick the box");
        verify(queries, never()).deleteUserRow(any());
    }

    @Test
    void aWrongOrMissingPasswordIsRefused() {
        for (String bad : new String[] {"wrong-password1", "", null}) {
            assertThatThrownBy(() -> service.deleteAccount(ME, bad, true))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining("password is not correct");
        }
        verify(queries, never()).deleteUserRow(any());
    }

    // ------------------------------------------------------------ refusals

    @Test
    void openOrdersBlockTheDeletion() {
        when(queries.countOpenOrders(ME)).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteAccount(ME, PASSWORD, true))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("paid, shipped or delivered");
        verify(queries, never()).deleteUserRow(any());
    }

    @Test
    void anAcceptedOfferThatCanStillBeCheckedOutBlocksTheDeletion() {
        when(queries.countOpenAcceptedOffers(eq(ME), any(LocalDateTime.class))).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteAccount(ME, PASSWORD, true))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("accepted offer");
    }

    @Test
    void moneyInTheWalletBlocksTheDeletion() {
        wallet.setBalance(new BigDecimal("0.01"));

        assertThatThrownBy(() -> service.deleteAccount(ME, PASSWORD, true))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("Withdraw");
        verify(queries, never()).deleteUserRow(any());
        verify(queries, never()).deleteFollows(any());
    }

    @Test
    void theLastAdministratorCannotLeave() {
        me.setRole(Role.ADMIN);
        when(users.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(1L);

        assertThatThrownBy(() -> service.deleteAccount(ME, PASSWORD, true))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("only administrator");
    }

    @Test
    void anAdministratorMayLeaveWhenAnotherOneRemains() {
        me.setRole(Role.ADMIN);
        when(users.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(2L);

        assertThat(service.deleteAccount(ME, PASSWORD, true)).isEqualTo(AccountDeletionService.Outcome.DELETED);
    }

    // ------------------------------------------------------------ outcomes

    @Test
    void withoutSharedHistoryTheRowIsDeletedAfterTheFollows() {
        when(queries.hasSharedHistory(ME)).thenReturn(false);
        when(queries.photoPaths(ME)).thenReturn(List.of("listings/1/a.jpg", "demo/lamp.svg"));

        AccountDeletionService.Outcome outcome = service.deleteAccount(ME, PASSWORD, true);

        assertThat(outcome).isEqualTo(AccountDeletionService.Outcome.DELETED);
        verify(queries).deleteFollows(ME);
        verify(queries).deleteUserRow(ME);
        // no transaction in a unit test: the files go at once; demo photos are not ours to delete
        verify(files).delete("listings/1/a.jpg");
        verify(files).delete("avatars/mikel.png");
        verify(files, never()).delete("demo/lamp.svg");
    }

    @Test
    void withSharedHistoryTheAccountIsAnonymisedInstead() {
        me.setRole(Role.ADMIN);
        when(users.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE)).thenReturn(2L);
        when(queries.hasSharedHistory(ME)).thenReturn(true);
        Listing active = listing(1001L, me, ListingStatus.ACTIVE);
        Listing hidden = listing(1002L, me, ListingStatus.HIDDEN);
        Listing sold = listing(1003L, me, ListingStatus.SOLD);
        when(queries.lockOwnListings(ME)).thenReturn(List.of(active, hidden, sold));
        String oldHash = me.getPasswordHash();

        AccountDeletionService.Outcome outcome = service.deleteAccount(ME, PASSWORD, true);

        assertThat(outcome).isEqualTo(AccountDeletionService.Outcome.ANONYMISED);
        assertThat(me.getEmail()).isEqualTo("deleted-3@rehand.invalid");
        assertThat(me.getUsername()).isEqualTo("deleted-user-3");
        assertThat(me.getCity()).isNull();
        assertThat(me.getBio()).isNull();
        assertThat(me.getAvatarPath()).isNull();
        assertThat(me.getRole()).isEqualTo(Role.MEMBER);
        assertThat(me.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(me.getPasswordHash()).isNotEqualTo(oldHash);
        assertThat(encoder.matches(PASSWORD, me.getPasswordHash())).isFalse();
        assertThat(active.getStatus()).isEqualTo(ListingStatus.REMOVED);
        assertThat(hidden.getStatus()).isEqualTo(ListingStatus.REMOVED);
        assertThat(sold.getStatus()).isEqualTo(ListingStatus.SOLD);
        verify(queries).deleteFollows(ME);
        verify(queries).deletePrivateRows(ME);
        verify(queries, never()).deleteUserRow(any());
        verify(files).delete("avatars/mikel.png");
    }

    @Test
    void anAnonymisedNameThatIsAlreadyTakenGetsARandomTail() {
        when(queries.hasSharedHistory(ME)).thenReturn(true);
        when(users.existsByUsernameIgnoreCase("deleted-user-3")).thenReturn(true);

        service.deleteAccount(ME, PASSWORD, true);

        assertThat(me.getUsername()).startsWith("deleted-user-3-");
        assertThat(me.getEmail()).isEqualTo("deleted-3@rehand.invalid");
    }

    // ------------------------------------------------------------ pending offers

    @Test
    void pendingOffersAreWithdrawnOrDeclinedAndTheOtherSideIsTold() {
        when(queries.hasSharedHistory(ME)).thenReturn(true);
        LocalDateTime now = LocalDateTime.now().minusHours(1);
        // I offered on ausra's listing: withdrawn
        Offer mine = Offer.fromBuyer(listing(1000L, other, ListingStatus.ACTIVE), me, new BigDecimal("30.00"), now);
        ReflectionTestUtils.setField(mine, "id", 7000L);
        // ausra offered on my listing: declined
        Offer theirs = Offer.fromBuyer(listing(1010L, me, ListingStatus.ACTIVE), other, new BigDecimal("35.00"), now);
        ReflectionTestUtils.setField(theirs, "id", 7001L);
        when(queries.lockPendingOffers(ME)).thenReturn(List.of(mine, theirs));

        service.deleteAccount(ME, PASSWORD, true);

        assertThat(mine.getStatus()).isEqualTo(OfferStatus.WITHDRAWN);
        assertThat(theirs.getStatus()).isEqualTo(OfferStatus.REJECTED);
        verify(notifications).notify(eq(other), eq(NotificationType.OFFER_ANSWERED), anyString(), eq("/offers/7000"));
        verify(notifications).notify(eq(other), eq(NotificationType.OFFER_ANSWERED), anyString(), eq("/offers/7001"));
    }

    @Test
    void emptyBalanceRule() {
        assertThat(AccountDeletionService.isEmpty(null)).isTrue();
        assertThat(AccountDeletionService.isEmpty(new BigDecimal("0.00"))).isTrue();
        assertThat(AccountDeletionService.isEmpty(new BigDecimal("0.01"))).isFalse();
    }
}
