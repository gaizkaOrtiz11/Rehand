package com.rehand.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.ItemCondition;
import com.rehand.domain.SavedSearch;
import com.rehand.domain.UserStatus;

public interface SavedSearchRepository extends JpaRepository<SavedSearch, Long> {

    /** A member's saved searches with the category loaded, newest first. */
    @Query("select s from SavedSearch s left join fetch s.category where s.user.id = :userId "
            + "order by s.createdAt desc, s.id desc")
    List<SavedSearch> findAllByUser(@Param("userId") Long userId);

    long countByUserId(Long userId);

    @Query("select s from SavedSearch s where s.id = :id and s.user.id = :userId")
    Optional<SavedSearch> findOwned(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * Saved searches with alerts on that could match a new listing: the price and condition columns are
     * checked here, keyword, category and city in memory ({@link SavedSearch#matches}). The seller's own
     * searches and banned members are left out.
     */
    @Query("select s from SavedSearch s join fetch s.user u left join fetch s.category "
            + "where s.notify = true and u.id <> :sellerId and u.status = :status "
            + "and (s.minPrice is null or s.minPrice <= :price) "
            + "and (s.maxPrice is null or s.maxPrice >= :price) "
            + "and (s.condition is null or s.condition = :condition) "
            + "order by s.id")
    List<SavedSearch> findAlertCandidates(@Param("sellerId") Long sellerId,
                                          @Param("status") UserStatus status,
                                          @Param("price") BigDecimal price,
                                          @Param("condition") ItemCondition condition);
}
