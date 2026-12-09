package com.rehand.repository;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Follow;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;

/** Who follows whom. The id is the pair (follower, followed): use {@code existsById(new Follow.Key(a, b))}. */
public interface FollowRepository extends JpaRepository<Follow, Follow.Key> {

    @Query("select count(f) from Follow f where f.id.followedId = :userId")
    long countFollowers(@Param("userId") Long userId);

    /** Followers of a seller whose account has the given status (new-listing alerts skip banned members). */
    @Query("select f.follower from Follow f where f.id.followedId = :sellerId and f.follower.status = :status")
    List<User> findFollowers(@Param("sellerId") Long sellerId, @Param("status") UserStatus status);

    /** One page of the sellers a member follows, with the seller loaded, most recent first. */
    @Query(value = "select f from Follow f join fetch f.followed "
            + "where f.id.followerId = :userId order by f.createdAt desc, f.id.followedId desc",
            countQuery = "select count(f) from Follow f where f.id.followerId = :userId")
    Page<Follow> findPageByFollower(@Param("userId") Long userId, Pageable pageable);
}
