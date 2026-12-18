package com.kuizu.repository;

import com.kuizu.entity.Exam;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExamRepository extends JpaRepository<Exam, Long> {
    Optional<Exam> findByUniqueLink(String uniqueLink);
    List<Exam> findByTitleContainingIgnoreCase(String title);
}
