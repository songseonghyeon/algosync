package com.algosync.backend.domain.submission;

import com.algosync.backend.domain.problem.ProblemJpaRepository;
import com.algosync.backend.domain.users.UserJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@Transactional
class SubmissionRegistrationTests {
    @Test
    void duplicateRegistrationPreservesOriginalRows(@Autowired JdbcTemplate jdbc,
            @Autowired ProblemJpaRepository problems, @Autowired UserJpaRepository users) {
        // 같은 연결에서만 보이는 임시 테이블로 기존 데이터와 분리한다.
        jdbc.execute("""
                CREATE TEMP TABLE problems (
                    problem_id bigint PRIMARY KEY, title text, level integer, category text
                ) ON COMMIT DROP
                """);
        jdbc.execute("""
                CREATE TEMP TABLE users (
                    user_id bigint PRIMARY KEY, created_at timestamptz NOT NULL
                ) ON COMMIT DROP
                """);

        assertEquals(1, users.insertIfAbsent(7L));
        assertEquals(0, users.insertIfAbsent(7L));
        assertEquals(1, problems.insertIfAbsent(42L, "Original", 1, "Sort"));
        assertEquals(0, problems.insertIfAbsent(42L, "Changed", 2, "Stack"));

        var problem = problems.findById(42L).orElseThrow();
        assertEquals("Original", problem.getTitle());
        assertEquals(1, problem.getLevel());
        assertEquals("Sort", problem.getCategory());
        assertNotNull(users.findById(7L).orElseThrow().getCreatedAt());
    }
}
