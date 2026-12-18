package com.kuizu.controller;

import com.kuizu.dto.ResultDetailDto;
import com.kuizu.dto.SubmissionDto;
import com.kuizu.entity.Result;
import com.kuizu.service.ResultService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class ResultController {

    @Autowired
    private ResultService resultService;

    @PostMapping("/api/exam/submit")
    public ResponseEntity<Result> submitExam(@RequestBody SubmissionDto submission) {
        Result result = resultService.submitExam(submission);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/api/results/{examId}")
    public ResponseEntity<List<Result>> getResults(@PathVariable Long examId) {
        List<Result> results = resultService.getResultsByExam(examId);
        return ResponseEntity.ok(results);
    }

    @GetMapping("/api/results/detail/{resultId}")
    public ResponseEntity<?> getResultDetails(@PathVariable Long resultId) {
        try {
            ResultDetailDto detail = resultService.getResultDetails(resultId);
            return ResponseEntity.ok(detail);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
