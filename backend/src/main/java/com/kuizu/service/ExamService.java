package com.kuizu.service;

import com.kuizu.dto.ExamDetailsDto;
import com.kuizu.entity.Exam;
import com.kuizu.entity.Question;
import com.kuizu.repository.ExamRepository;
import com.kuizu.repository.QuestionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import com.kuizu.dto.ExamSummaryDto;
import com.kuizu.repository.ResultRepository;

@Service
public class ExamService {

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private ResultRepository resultRepository;

    public Exam createExam(Exam exam) {
        String uniqueLink = UUID.randomUUID().toString().substring(0, 8);
        exam.setUniqueLink(uniqueLink);
        if (exam.getStatus() == null || exam.getStatus().isBlank()) {
            exam.setStatus("ACTIVE");
        } else {
            exam.setStatus(exam.getStatus().toUpperCase());
        }
        return examRepository.save(exam);
    }

    public Optional<Exam> getExamById(Long id) {
        return examRepository.findById(id);
    }

    public Exam updateExam(Long id, Exam updated) {
        Exam existing = examRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Exam not found with id: " + id));
        if (updated.getTitle() != null && !updated.getTitle().isBlank()) {
            existing.setTitle(updated.getTitle());
        }
        if (updated.getDescription() != null) {
            existing.setDescription(updated.getDescription());
        }
        if (updated.getTimer() != null && updated.getTimer() > 0) {
            existing.setTimer(updated.getTimer());
        }
        if (updated.getStatus() != null && !updated.getStatus().isBlank()) {
            existing.setStatus(updated.getStatus().toUpperCase());
        }
        return examRepository.save(existing);
    }

    public ExamDetailsDto getExamDetails(String uniqueLink) {
        Optional<Exam> examOpt = examRepository.findByUniqueLink(uniqueLink);
        if (examOpt.isPresent()) {
            Exam exam = examOpt.get();
            List<Question> questions = questionRepository.findByExamId(exam.getId());
            List<ExamDetailsDto.QuestionDto> questionDtos = questions.stream()
                    .map(q -> {
                        String type = q.getType() != null ? q.getType() : "MCQ";
                        List<String> rightOptions = null;
                        if ("MATCH_THE_PAIR".equals(type) && q.getCorrectAnswer() != null) {
                            rightOptions = new java.util.ArrayList<>(List.of(q.getCorrectAnswer().split(",")));
                            java.util.Collections.shuffle(rightOptions);
                        }
                        return new ExamDetailsDto.QuestionDto(
                                q.getId(), q.getText(), type,
                                q.getOption1(), q.getOption2(),
                                q.getOption3(), q.getOption4(),
                                q.getHint(), rightOptions);
                    })
                    .collect(Collectors.toList());
            return new ExamDetailsDto(exam, questionDtos);
        }
        return null;
    }

    public List<ExamSummaryDto> getAllExams() {
        List<Exam> exams = examRepository.findAll();
        return exams.stream().map(exam -> {
            int studentCount = resultRepository.countByExamId(exam.getId());
            int questionCount = questionRepository.countByExamId(exam.getId());
            return new ExamSummaryDto(exam, studentCount, questionCount);
        }).collect(Collectors.toList());
    }
}
