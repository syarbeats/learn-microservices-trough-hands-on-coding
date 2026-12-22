package com.example.shop.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.example.shop.user.model.EmailPurpose;
import com.example.shop.user.model.EmailToken;

public interface EmailTokenRepository extends JpaRepository<EmailToken, Long> {

    Optional<EmailToken> findByTokenHash(String tokenHash);

    Optional<EmailToken> findByUserIdAndPurpose(Long userId, EmailPurpose purpose);

    /** 0 when another request has used or replaced the token in the meantime. */
    @Modifying
    @Query("delete from EmailToken t where t.tokenHash = :tokenHash")
    int deleteByTokenHash(String tokenHash);

    @Modifying
    @Query("delete from EmailToken t where t.userId = :userId")
    void deleteByUserId(Long userId);
}
