package com.kuizu.repository;

import com.kuizu.entity.StudentAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StudentAnswerRepository extends JpaRepository<StudentAnswer, Long> {
    List<StudentAnswer> findByResultId(Long resultId);
    List<StudentAnswer> findByResultExamId(Long examId);
    List<StudentAnswer> findByResultStudentId(Long studentId);
    void deleteByQuestionId(Long questionId);
}
