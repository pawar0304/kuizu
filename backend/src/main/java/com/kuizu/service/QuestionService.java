package com.kuizu.service;

import com.kuizu.entity.Exam;
import com.kuizu.entity.Question;
import com.kuizu.repository.ExamRepository;
import com.kuizu.repository.QuestionRepository;
import com.kuizu.repository.StudentAnswerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class QuestionService {

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private StudentAnswerRepository studentAnswerRepository;

    public Question addQuestion(Question question) {
        if (question.getExam() != null && question.getExam().getId() != null) {
            Exam exam = examRepository.findById(question.getExam().getId())
                    .orElseThrow(() -> new IllegalArgumentException("Exam not found"));
            question.setExam(exam);
        }
        if (question.getType() == null || question.getType().isBlank()) {
            question.setType("MCQ");
        }
        if (question.getDifficulty() == null || question.getDifficulty().isBlank()) {
            question.setDifficulty("MEDIUM");
        }
        return questionRepository.save(question);
    }

    public List<Question> getQuestionsByExam(Long examId) {
        return questionRepository.findByExamId(examId);
    }

    public Question updateQuestion(Long id, Question updated) {
        Question existing = questionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Question not found with id: " + id));
        if (updated.getText() != null) existing.setText(updated.getText());
        if (updated.getType() != null) existing.setType(updated.getType());
        if (updated.getOption1() != null) existing.setOption1(updated.getOption1());
        if (updated.getOption2() != null) existing.setOption2(updated.getOption2());
        if (updated.getOption3() != null) existing.setOption3(updated.getOption3());
        if (updated.getOption4() != null) existing.setOption4(updated.getOption4());
        if (updated.getCorrectAnswer() != null) existing.setCorrectAnswer(updated.getCorrectAnswer());
        if (updated.getHint() != null) existing.setHint(updated.getHint());
        if (updated.getDifficulty() != null) existing.setDifficulty(updated.getDifficulty());
        if (updated.getTopic() != null) existing.setTopic(updated.getTopic());
        if (updated.getExplanation() != null) existing.setExplanation(updated.getExplanation());
        return questionRepository.save(existing);
    }

    @Transactional
    public void deleteQuestion(Long id) {
        studentAnswerRepository.deleteByQuestionId(id);
        questionRepository.deleteById(id);
    }
}
