package com.kuizu.controller;

import com.kuizu.dto.ExamDetailsDto;
import com.kuizu.entity.Exam;
import com.kuizu.service.ExamService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/exam")
public class ExamController {

    @Autowired
    private ExamService examService;

    @PostMapping("/create")
    public ResponseEntity<Exam> createExam(@RequestBody Exam exam) {
        Exam createdExam = examService.createExam(exam);
        return ResponseEntity.ok(createdExam);
    }

    @GetMapping("/id/{id}")
    public ResponseEntity<?> getExamById(@PathVariable Long id) {
        return examService.getExamById(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateExam(@PathVariable Long id, @RequestBody Exam exam) {
        try {
            return ResponseEntity.ok(examService.updateExam(id, exam));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{uniqueLink}")
    public ResponseEntity<?> getExam(@PathVariable String uniqueLink) {
        ExamDetailsDto examDetails = examService.getExamDetails(uniqueLink);
        if (examDetails != null) {
            String status = examDetails.getExam().getStatus();
            if (status != null && !"ACTIVE".equalsIgnoreCase(status)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(Map.of("error", "This exam is currently " + status.toLowerCase() + " and not accepting submissions.", "status", status));
            }
            return ResponseEntity.ok(examDetails);
        }
        return ResponseEntity.notFound().build();
    }

    @GetMapping("/all")
    public ResponseEntity<java.util.List<com.kuizu.dto.ExamSummaryDto>> getAllExams() {
        return ResponseEntity.ok(examService.getAllExams());
    }
}
