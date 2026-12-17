package com.algosync.backend.domain.users;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * 등록되지 않은 사용자만 추가합니다.
 */
@Service
@RequiredArgsConstructor
public class UserService {
    private final UserJpaRepository userJpaRepo;

    public void insertIfAbsent(Long userId) {
        userJpaRepo.insertIfAbsent(userId);
    }
}
