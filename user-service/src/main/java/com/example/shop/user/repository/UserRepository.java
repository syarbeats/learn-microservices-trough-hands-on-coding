package com.example.shop.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import com.example.shop.user.model.User;
import com.example.shop.user.model.UserRole;
import com.example.shop.user.model.UserStatus;

public interface UserRepository extends JpaRepository<User, Long> {

    List<User> findAllByOrderById();

    Optional<User> findByGoogleSubject(String googleSubject);

    Optional<User> findByEmail(String email);

    /** Locks the rows, so that two requests can't each remove one of the last two admins. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<User> findByRoleAndStatusOrderById(UserRole role, UserStatus status);
}
