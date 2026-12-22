package com.example.shop.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

import com.example.shop.user.model.User;
import com.example.shop.user.model.UserRole;
import com.example.shop.user.model.UserStatus;

public interface UserRepository extends JpaRepository<User, Long> {

    List<User> findAllByOrderById();

    Optional<User> findByGoogleSubject(String googleSubject);

    Optional<User> findByEmail(String email);

    /** Locks the row: requests that send or use this user's email links take turns. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> lockByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(Long id);

    /** Locks the rows, so that two requests can't each remove one of the last two admins. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<User> findByRoleAndStatusOrderById(UserRole role, UserStatus status);
}
