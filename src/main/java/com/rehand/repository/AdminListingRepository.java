package com.rehand.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;

/** Read-only queries of the admin area on {@code listings} (listing table, statistics, category checks). */
public interface AdminListingRepository extends Repository<Listing, Long> {

    /** Search by title or seller username in the given statuses, with seller and category fetched. */
    @Query(value = "select l from Listing l join fetch l.seller s join fetch l.category "
            + "where l.status in :statuses and (lower(l.title) like :q escape '!' or lower(s.username) like :q escape '!')",
            countQuery = "select count(l) from Listing l join l.seller s where l.status in :statuses "
            + "and (lower(l.title) like :q escape '!' or lower(s.username) like :q escape '!')")
    Page<Listing> search(@Param("q") String q,
                         @Param("statuses") Collection<ListingStatus> statuses,
                         Pageable pageable);

    long countByStatus(ListingStatus status);

    /** Listings in a category, whatever their status (a category with listings cannot be deleted). */
    long countByCategoryId(Long categoryId);

    /** Listing count per category id in every status, as rows of {categoryId, count}. */
    @Query("select l.category.id, count(l) from Listing l group by l.category.id")
    List<Object[]> countPerCategory();
}
