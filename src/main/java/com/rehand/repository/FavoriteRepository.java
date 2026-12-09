package com.rehand.repository;

import java.util.Collection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Favorite;
import com.rehand.domain.ListingStatus;

/** Saved listings. The id is the pair (user, listing): use {@code existsById(new Favorite.Key(u, l))}. */
public interface FavoriteRepository extends JpaRepository<Favorite, Favorite.Key> {

    @Query("select count(f) from Favorite f where f.id.listingId = :listingId")
    long countByListing(@Param("listingId") Long listingId);

    /** One page of a member's favorites with the listing loaded, newest first, only listings in the given statuses. */
    @Query(value = "select f from Favorite f join fetch f.listing l "
            + "where f.id.userId = :userId and l.status in :statuses order by f.createdAt desc, l.id desc",
            countQuery = "select count(f) from Favorite f join f.listing l "
            + "where f.id.userId = :userId and l.status in :statuses")
    Page<Favorite> findPageByUser(@Param("userId") Long userId,
                                  @Param("statuses") Collection<ListingStatus> statuses,
                                  Pageable pageable);
}
