package com.algosync.backend.domain.problem;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.algosync.backend.domain.problem.entity.ProblemEntity;

public interface ProblemJpaRepository extends JpaRepository<ProblemEntity, Long> {
    @Transactional
    @Modifying
    @NativeQuery("""
            INSERT INTO problems (problem_id, title, level, category)
            VALUES (:problemId, :title, :level, :category)
            ON CONFLICT (problem_id) DO NOTHING
            """)
    int insertIfAbsent(@Param("problemId") Long problemId, @Param("title") String title,
                       @Param("level") int level, @Param("category") String category);
}
