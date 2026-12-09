package com.rehand.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Report;
import com.rehand.domain.ReportStatus;

/**
 * Reports. Every list query fetches the reporter and both possible targets (with the seller of a
 * reported listing), because the pages show them and open-in-view is off.
 */
public interface ReportRepository extends JpaRepository<Report, Long> {

    String FETCH = "select r from Report r join fetch r.reporter left join fetch r.listing l "
            + "left join fetch l.seller left join fetch r.reportedUser ";

    /** The admin list, filtered by status (the service passes every status for "all"). */
    @Query(value = FETCH + "where r.status in :statuses",
            countQuery = "select count(r) from Report r where r.status in :statuses")
    Page<Report> findByStatuses(@Param("statuses") Collection<ReportStatus> statuses, Pageable pageable);

    /** The reports a member sent, newest first. */
    @Query(value = FETCH + "where r.reporter.id = :reporterId",
            countQuery = "select count(r) from Report r where r.reporter.id = :reporterId")
    Page<Report> findSentBy(@Param("reporterId") Long reporterId, Pageable pageable);

    /** One report with reporter, targets and the admin who handled it. */
    @Query(FETCH + "left join fetch r.handledBy where r.id = :id")
    Optional<Report> findDetailById(@Param("id") Long id);

    /** The report row with a lock, so two admins cannot handle the same report at once. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Report r where r.id = :id")
    Optional<Report> findByIdForUpdate(@Param("id") Long id);

    boolean existsByReporterIdAndListingIdAndStatus(Long reporterId, Long listingId, ReportStatus status);

    boolean existsByReporterIdAndReportedUserIdAndStatus(Long reporterId, Long reportedUserId, ReportStatus status);

    /** Other OPEN reports about the same listing (closed together when the listing is removed). */
    @Query("select r from Report r where r.listing.id = :listingId and r.status = com.rehand.domain.ReportStatus.OPEN "
            + "and r.id <> :exceptId")
    List<Report> findOpenAboutListing(@Param("listingId") Long listingId, @Param("exceptId") Long exceptId);

    /** Other OPEN reports about the member or one of their listings (closed together when the member is banned). */
    @Query("select r from Report r left join r.listing l where r.status = com.rehand.domain.ReportStatus.OPEN "
            + "and r.id <> :exceptId and (r.reportedUser.id = :userId or l.seller.id = :userId)")
    List<Report> findOpenAboutUser(@Param("userId") Long userId, @Param("exceptId") Long exceptId);

    long countByStatus(ReportStatus status);

    /** OPEN reports about this listing (shown on the admin listing table). */
    long countByListingIdAndStatus(Long listingId, ReportStatus status);
}
