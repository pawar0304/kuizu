package com.kuizu.dto;

import com.kuizu.entity.Result;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResultDetailDto {
    private Result result;
    private int totalQuestions;
    private List<AnswerReviewItem> answers;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnswerReviewItem {
        private Long questionId;
        private int questionNumber;
        private String text;
        private String topic;
        private String difficulty;
        private String selectedAnswer;
        private String correctAnswer;
        private boolean correct;
        private String hint;
        private String explanation;
    }
}
