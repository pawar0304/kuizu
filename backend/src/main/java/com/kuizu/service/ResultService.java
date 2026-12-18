package com.kuizu.service;

import com.kuizu.dto.ResultDetailDto;
import com.kuizu.dto.SubmissionDto;
import com.kuizu.entity.Exam;
import com.kuizu.entity.Question;
import com.kuizu.entity.Result;
import com.kuizu.entity.Student;
import com.kuizu.entity.StudentAnswer;
import com.kuizu.repository.ExamRepository;
import com.kuizu.repository.QuestionRepository;
import com.kuizu.repository.ResultRepository;
import com.kuizu.repository.StudentAnswerRepository;
import com.kuizu.repository.StudentRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
public class ResultService {

    @Autowired
    private ResultRepository resultRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private StudentAnswerRepository studentAnswerRepository;

    @Transactional
    public Result submitExam(SubmissionDto submission) {
        List<Question> questions = questionRepository.findByExamId(submission.getExamId());
        Map<Long, String> submittedAnswers = submission.getAnswers() != null
                ? submission.getAnswers()
                : Collections.emptyMap();

        int score = 0;
        int totalQuestions = questions.size();

        Student student = studentRepository.findById(submission.getStudentId()).orElseThrow();
        Exam exam = examRepository.findById(submission.getExamId()).orElseThrow();

        List<StudentAnswer> answerEntities = new ArrayList<>();
        for (Question q : questions) {
            String selectedOption = submittedAnswers.get(q.getId());
            boolean isCorrect = selectedOption != null && selectedOption.equals(q.getCorrectAnswer());
            if (isCorrect) {
                score++;
            }
            StudentAnswer sa = new StudentAnswer();
            sa.setQuestion(q);
            sa.setSelectedAnswer(selectedOption);
            sa.setCorrect(isCorrect);
            answerEntities.add(sa);
        }

        double percentage = totalQuestions > 0 ? ((double) score / totalQuestions) * 100 : 0;

        Result result = new Result();
        result.setStudent(student);
        result.setExam(exam);
        result.setScore(score);
        result.setPercentage(percentage);

        Result savedResult = resultRepository.save(result);
        for (StudentAnswer sa : answerEntities) {
            sa.setResult(savedResult);
        }
        studentAnswerRepository.saveAll(answerEntities);
        return savedResult;
    }

    public List<Result> getResultsByExam(Long examId) {
        return resultRepository.findByExamId(examId);
    }

    public ResultDetailDto getResultDetails(Long resultId) {
        Result result = resultRepository.findById(resultId)
                .orElseThrow(() -> new IllegalArgumentException("Result not found: " + resultId));
        List<StudentAnswer> answers = studentAnswerRepository.findByResultId(resultId);
        List<Question> examQuestions = questionRepository.findByExamId(result.getExam().getId());

        List<ResultDetailDto.AnswerReviewItem> items = new ArrayList<>();
        for (int i = 0; i < answers.size(); i++) {
            StudentAnswer sa = answers.get(i);
            Question q = sa.getQuestion();
            items.add(new ResultDetailDto.AnswerReviewItem(
                    q.getId(),
                    i + 1,
                    q.getText(),
                    q.getTopic(),
                    q.getDifficulty(),
                    sa.getSelectedAnswer(),
                    q.getCorrectAnswer(),
                    sa.isCorrect(),
                    q.getHint(),
                    q.getExplanation()
            ));
        }

        int total = !examQuestions.isEmpty() ? examQuestions.size() : items.size();
        return new ResultDetailDto(result, total, items);
    }
}
