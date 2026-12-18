package com.kuizu.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "questions")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "exam_id")
    private Exam exam;

    private String type = "MCQ";

    @Column(columnDefinition = "TEXT")
    private String text;

    private String option1;
    private String option2;
    private String option3;
    private String option4;

    private String correctAnswer;

    @Column(columnDefinition = "TEXT")
    private String hint;

    private String difficulty = "MEDIUM";

    private String topic;

    @Column(columnDefinition = "TEXT")
    private String explanation;
}
