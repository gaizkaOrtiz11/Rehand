package com.rehand.service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingPhoto;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.NotificationType;
import com.rehand.domain.Offer;
import com.rehand.domain.Party;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.domain.Wallet;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.UserRepository;
import com.rehand.repository.WalletRepository;

/**
 * "Delete account" (POST /profile/delete). The member confirms with the password and a checkbox.
 *
 * <p>Refused while something is still in progress:</p>
 * <ul>
 *   <li>an order in PAID, SHIPPED or DELIVERED, as buyer or seller (money or goods are on the way);</li>
 *   <li>an ACCEPTED offer that can still be checked out, as buyer or seller;</li>
 *   <li>a wallet balance other than zero (withdraw it first: the money would be lost);</li>
 *   <li>being the last active administrator.</li>
 * </ul>
 * PENDING offers do not block: they are closed automatically (withdrawn when the member made them, declined
 * when the other side did) and the other member is notified.
 *
 * <p>Then, because {@code users.status} only allows ACTIVE and BANNED (the schema stays unchanged, and BANNED
 * would be a lie), there are two outcomes:</p>
 * <ul>
 *   <li>{@link Outcome#DELETED}: nobody else's records point at the account (no order, review, chat message or
 *       report): follows are deleted (RESTRICT keys) and the user row is deleted; the database cascades to the
 *       wallet, listings, photos, offers, favorites, saved searches and notifications. Photo files are removed
 *       from disk after the commit.</li>
 *   <li>{@link Outcome#ANONYMISED}: otherwise. Orders, reviews and chats of other members stay whole, but the
 *       account loses everything personal: e-mail {@code deleted-<id>@rehand.invalid}, username
 *       {@code deleted-user-<id>}, no city, bio or avatar, role MEMBER, a random unusable password hash. Listings
 *       that are not sold become REMOVED; follows, favorites, saved searches and own notifications are deleted.
 *       The empty wallet and its ledger stay as the financial record.</li>
 * </ul>
 * The caller expires every session of the account and logs the browser out.
 */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    public enum Outcome { DELETED, ANONYMISED }

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final AccountDeletionQueries queries;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;
    private final FileStorageService fileStorageService;

    public AccountDeletionService(UserRepository userRepository,
                                  WalletRepository walletRepository,
                                  AccountDeletionQueries queries,
                                  PasswordEncoder passwordEncoder,
                                  NotificationService notificationService,
                                  FileStorageService fileStorageService) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.queries = queries;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
        this.fileStorageService = fileStorageService;
    }

    /**
     * Deletes or anonymises the account.
     *
     * @throws BusinessRuleException with a message for the member when a rule refuses it
     */
    @Transactional
    public Outcome deleteAccount(Long userId, String password, boolean understood) {
        if (!understood) {
            throw new BusinessRuleException("Tick the box to confirm that you understand that this cannot be undone.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User " + userId + " not found"));
        if (password == null || password.isEmpty() || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BusinessRuleException("The password is not correct, so your account was not deleted.");
        }
        if (user.isAdmin() && userRepository.countByRoleAndStatus(Role.ADMIN, UserStatus.ACTIVE) <= 1) {
            throw new BusinessRuleException("You are the only administrator. Make another member an administrator first.");
        }

        // Lock order of the whole application: listing rows, then offer rows, then the wallet row.
        List<Listing> listings = queries.lockOwnListings(userId);
        if (queries.countOpenOrders(userId) > 0) {
            throw new BusinessRuleException("You have orders that are paid, shipped or delivered but not completed yet. "
                    + "Finish or cancel them first, then delete your account.");
        }
        LocalDateTime now = LocalDateTime.now();
        if (queries.countOpenAcceptedOffers(userId, now) > 0) {
            throw new BusinessRuleException("You have an accepted offer that can still be checked out. "
                    + "Wait until it is bought or expires, then delete your account.");
        }
        boolean keepRow = queries.hasSharedHistory(userId);
        List<Offer> pending = queries.lockPendingOffers(userId);

        Wallet wallet = walletRepository.findByUserIdForUpdate(userId).orElse(null);
        if (wallet != null && !isEmpty(wallet.getBalance())) {
            throw new BusinessRuleException("Your wallet still holds " + OrderService.euro(wallet.getBalance())
                    + ". Withdraw it to your bank account first, then delete your account.");
        }

        closePendingOffers(user, pending, keepRow);
        queries.deleteFollows(userId);
        String avatar = user.getAvatarPath();

        if (keepRow) {
            anonymise(user, listings);
            queries.deletePrivateRows(userId);
            afterCommit(List.of(avatar == null ? "" : avatar));
            log.info("Account {} anonymised at the member's request.", userId);
            return Outcome.ANONYMISED;
        }

        List<String> files = new ArrayList<>(queries.photoPaths(userId));
        files.add(avatar == null ? "" : avatar);
        queries.deleteUserRow(userId);
        afterCommit(files);
        log.info("Account {} deleted at the member's request.", userId);
        return Outcome.DELETED;
    }

    /** Withdraws the PENDING offers the member made and declines the ones waiting for the member's answer. */
    void closePendingOffers(User user, List<Offer> pending, boolean linksStay) {
        for (Offer offer : pending) {
            if (!offer.isPending()) {
                continue;
            }
            Party mine = offer.partyOf(user.getId());
            if (mine == null) {
                continue;
            }
            if (offer.getMadeBy() == mine) {
                offer.withdraw();
            } else {
                offer.reject();
            }
            User other = offer.userOf(mine == Party.BUYER ? Party.SELLER : Party.BUYER);
            notificationService.notify(other, NotificationType.OFFER_ANSWERED,
                    user.getUsername() + " closed their account, so the offer of " + OrderService.euro(offer.getAmount())
                            + " for \"" + offer.getListing().getTitle() + "\" is closed.",
                    linksStay ? "/offers/" + offer.getId() : null);
        }
    }

    /** Removes every personal detail and makes the account unusable, keeping the row for other members' history. */
    void anonymise(User user, List<Listing> listings) {
        Long id = user.getId();
        for (Listing listing : listings) {
            if (listing.getStatus() != ListingStatus.SOLD) {
                listing.setStatus(ListingStatus.REMOVED);
            }
        }
        user.setEmail(free("deleted-" + id, "@rehand.invalid", true));
        user.setUsername(free("deleted-user-" + id, "", false));
        user.setCity(null);
        user.setBio(null);
        user.setAvatarPath(null);
        user.setRole(Role.MEMBER);
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordHash(passwordEncoder.encode(randomSecret()));
        userRepository.save(user);
    }

    /** {@code base + suffix}, or with a random tail when a member already registered exactly that value. */
    private String free(String base, String suffix, boolean email) {
        String candidate = base + suffix;
        while (email ? userRepository.existsByEmailIgnoreCase(candidate) : userRepository.existsByUsernameIgnoreCase(candidate)) {
            candidate = base + "-" + Integer.toHexString(RANDOM.nextInt(0x10000)) + suffix;
        }
        return candidate;
    }

    private static String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    /** Deletes the files once the transaction has committed (at once when there is no transaction, as in unit tests). */
    private void afterCommit(List<String> paths) {
        Runnable delete = () -> {
            for (String path : paths) {
                if (path == null || path.isBlank() || path.startsWith(ListingPhoto.DEMO_PREFIX)) {
                    continue;
                }
                try {
                    fileStorageService.delete(path);
                } catch (RuntimeException e) {
                    log.warn("Could not delete {} of a deleted account: {}", path, e.getMessage());
                }
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete.run();
                }
            });
        } else {
            delete.run();
        }
    }

    /** Package-private for tests: the balance rule on its own. */
    static boolean isEmpty(BigDecimal balance) {
        return balance == null || balance.signum() == 0;
    }
}
