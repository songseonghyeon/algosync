package com.algosync.backend.domain.users;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.algosync.backend.domain.users.entity.UserEntity;

public interface UserJpaRepository extends JpaRepository<UserEntity, Long> {
    @Transactional
    @Modifying
    @NativeQuery("""
            INSERT INTO users (user_id, created_at)
            VALUES (:userId, CURRENT_TIMESTAMP)
            ON CONFLICT (user_id) DO NOTHING
            """)
    int insertIfAbsent(@Param("userId") Long userId);
}
