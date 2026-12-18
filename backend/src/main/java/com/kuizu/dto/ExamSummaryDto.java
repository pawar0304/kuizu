package com.kuizu.dto;

import com.kuizu.entity.Exam;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExamSummaryDto {
    private Long id;
    private String title;
    private String description;
    private Integer timer;
    private String uniqueLink;
    private String status;
    private int studentCount;
    private int questionCount;

    public ExamSummaryDto(Exam exam, int studentCount, int questionCount) {
        this.id = exam.getId();
        this.title = exam.getTitle();
        this.description = exam.getDescription();
        this.timer = exam.getTimer();
        this.uniqueLink = exam.getUniqueLink();
        this.status = exam.getStatus() != null ? exam.getStatus() : "ACTIVE";
        this.studentCount = studentCount;
        this.questionCount = questionCount;
    }
}
