package com.kuizu;

import com.kuizu.ai.AiChatDtos;
import com.kuizu.ai.AiLlmClient;
import com.kuizu.ai.AiToolExecutor;
import com.kuizu.dto.SubmissionDto;
import com.kuizu.entity.Exam;
import com.kuizu.entity.Question;
import com.kuizu.entity.Result;
import com.kuizu.entity.Student;
import com.kuizu.repository.ExamRepository;
import com.kuizu.repository.QuestionRepository;
import com.kuizu.service.ResultService;
import com.kuizu.service.StudentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class AiChatbotIntegrationTests {

    @Autowired
    private AiLlmClient aiLlmClient;

    @Autowired
    private AiToolExecutor toolExecutor;

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private StudentService studentService;

    @Autowired
    private ResultService resultService;

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void allMcpCapabilitiesWorkEndToEndWithMysql() {
        // 1. Create Exam via Chat
        AiChatDtos.ChatRequest createReq = new AiChatDtos.ChatRequest();
        createReq.setRole("ADMIN");
        createReq.setMessage("Create a new 30-minute exam titled 'Advanced CSS & Grid' with description 'Midterm assessment'");
        AiChatDtos.ChatResponse createResp = aiLlmClient.chat(createReq);
        assertTrue(createResp.isDataChanged());
        assertTrue(createResp.getReply().contains("Advanced CSS & Grid"));

        Exam createdExam = examRepository.findByTitleContainingIgnoreCase("Advanced CSS & Grid").get(0);
        assertEquals(30, createdExam.getTimer());
        assertEquals("ACTIVE", createdExam.getStatus());

        // 2. Generate Questions on the Fly
        AiChatDtos.ChatContext adminCtx = new AiChatDtos.ChatContext();
        adminCtx.setExamId(createdExam.getId());

        AiChatDtos.ChatRequest genReq = new AiChatDtos.ChatRequest();
        genReq.setRole("ADMIN");
        genReq.setContext(adminCtx);
        genReq.setMessage("Generate 5 multiple-choice questions about React state management");
        AiChatDtos.ChatResponse genResp = aiLlmClient.chat(genReq);
        assertTrue(genResp.isDataChanged());
        List<Question> afterGen = questionRepository.findByExamId(createdExam.getId());
        assertEquals(5, afterGen.size());

        // 3. Bulk Import & Formatting
        AiChatDtos.ChatRequest importReq = new AiChatDtos.ChatRequest();
        importReq.setRole("ADMIN");
        importReq.setContext(adminCtx);
        importReq.setMessage("""
                Bulk import:
                1. Which CSS property creates grid columns?
                A) grid-template-columns
                B) flex-wrap
                C) float
                D) display-inline
                Answer: A
                """);
        AiChatDtos.ChatResponse importResp = aiLlmClient.chat(importReq);
        assertTrue(importResp.isDataChanged());
        List<Question> afterImport = questionRepository.findByExamId(createdExam.getId());
        assertEquals(6, afterImport.size());

        // 4. Difficulty Adjustment
        AiChatDtos.ChatRequest diffReq = new AiChatDtos.ChatRequest();
        diffReq.setRole("ADMIN");
        diffReq.setContext(adminCtx);
        diffReq.setMessage("Make the questions in this exam harder");
        AiChatDtos.ChatResponse diffResp = aiLlmClient.chat(diffReq);
        assertTrue(diffResp.isDataChanged());
        assertTrue(questionRepository.findByExamId(createdExam.getId()).stream()
                .allMatch(q -> "HARD".equals(q.getDifficulty())));

        // 5. Update Timers & Settings
        AiChatDtos.ChatRequest updateReq = new AiChatDtos.ChatRequest();
        updateReq.setRole("ADMIN");
        updateReq.setContext(adminCtx);
        updateReq.setMessage("Update exam timer to 45 minutes and set status to ACTIVE");
        AiChatDtos.ChatResponse updateResp = aiLlmClient.chat(updateReq);
        assertTrue(updateResp.isDataChanged());
        assertEquals(45, examRepository.findById(createdExam.getId()).orElseThrow().getTimer());

        // 6. Simulate Student Submission (3 right, 3 wrong)
        Student student = new Student();
        student.setName("Test Student");
        student.setPrn("PRN-TEST-999");
        student = studentService.registerStudent(student);

        Map<Long, String> answers = new HashMap<>();
        for (int i = 0; i < afterImport.size(); i++) {
            Question q = afterImport.get(i);
            answers.put(q.getId(), i < 3 ? q.getCorrectAnswer() : "Wrong Choice");
        }
        SubmissionDto sub = new SubmissionDto();
        sub.setExamId(createdExam.getId());
        sub.setStudentId(student.getId());
        sub.setAnswers(answers);
        Result savedResult = resultService.submitExam(sub);
        assertEquals(3, savedResult.getScore());

        // 7. Teacher Analytics: Performance Summary, Weak Questions, PRN Report
        AiChatDtos.ChatRequest perfReq = new AiChatDtos.ChatRequest();
        perfReq.setRole("ADMIN");
        perfReq.setContext(adminCtx);
        perfReq.setMessage("How did the class perform on Advanced CSS & Grid overall?");
        AiChatDtos.ChatResponse perfResp = aiLlmClient.chat(perfReq);
        assertTrue(perfResp.getReply().contains("50.0%"));

        AiChatDtos.ChatRequest weakReq = new AiChatDtos.ChatRequest();
        weakReq.setRole("ADMIN");
        weakReq.setContext(adminCtx);
        weakReq.setMessage("Which questions did students struggle with the most in Exam #" + createdExam.getId() + "?");
        AiChatDtos.ChatResponse weakResp = aiLlmClient.chat(weakReq);
        assertTrue(weakResp.getReply().contains("100.0% wrong"));

        AiChatDtos.ChatRequest prnReq = new AiChatDtos.ChatRequest();
        prnReq.setRole("ADMIN");
        prnReq.setMessage("Show me the history and weak areas for student PRN PRN-TEST-999");
        AiChatDtos.ChatResponse prnResp = aiLlmClient.chat(prnReq);
        assertTrue(prnResp.getReply().contains("Test Student"));

        // 8. Student Support: Explain Incorrect Answers & Personalized Study Plan
        AiChatDtos.ChatContext studentCtx = new AiChatDtos.ChatContext();
        studentCtx.setResultId(savedResult.getId());
        studentCtx.setStudentId(student.getId());

        AiChatDtos.ChatRequest explainReq = new AiChatDtos.ChatRequest();
        explainReq.setRole("STUDENT");
        explainReq.setContext(studentCtx);
        explainReq.setMessage("Why was question 4 incorrect?");
        AiChatDtos.ChatResponse explainResp = aiLlmClient.chat(explainReq);
        assertTrue(explainResp.getReply().contains("Q4"));
        assertTrue(explainResp.getReply().contains("Wrong Choice"));

        AiChatDtos.ChatRequest planReq = new AiChatDtos.ChatRequest();
        planReq.setRole("STUDENT");
        planReq.setContext(studentCtx);
        planReq.setMessage("Generate a personalized study plan based on my quiz results");
        AiChatDtos.ChatResponse planResp = aiLlmClient.chat(planReq);
        assertTrue(planResp.getReply().contains("Personalized Study Plan"));

        // 9. Role Enforcement: Student cannot invoke admin tool
        AtomicBoolean changed = new AtomicBoolean(false);
        var denied = toolExecutor.executeTool("STUDENT", "create_exam",
                mapper.createObjectNode().put("title", "Hack"), studentCtx, changed, new ArrayList<>());
        assertTrue(denied.has("error"));
        assertFalse(changed.get());

        // 10. Automatic Page Navigation
        AiChatDtos.ChatRequest navCreateReq = new AiChatDtos.ChatRequest();
        navCreateReq.setRole("ADMIN");
        navCreateReq.setMessage("Create a new 25-minute exam titled 'Nav Test Exam' and open it");
        AiChatDtos.ChatResponse navCreateResp = aiLlmClient.chat(navCreateReq);
        Exam navExam = examRepository.findByTitleContainingIgnoreCase("Nav Test Exam").get(0);
        assertEquals("/admin/exam/" + navExam.getId() + "/questions", navCreateResp.getNavigateTo());

        AiChatDtos.ChatRequest navResultsReq = new AiChatDtos.ChatRequest();
        navResultsReq.setRole("ADMIN");
        navResultsReq.setMessage("Open results for Nav Test Exam");
        assertEquals("/admin/results/" + navExam.getId(), aiLlmClient.chat(navResultsReq).getNavigateTo());

        AiChatDtos.ChatRequest navDashReq = new AiChatDtos.ChatRequest();
        navDashReq.setRole("ADMIN");
        navDashReq.setMessage("Go to dashboard");
        assertEquals("/admin/dashboard", aiLlmClient.chat(navDashReq).getNavigateTo());

        AiChatDtos.ChatRequest navCreatePageReq = new AiChatDtos.ChatRequest();
        navCreatePageReq.setRole("ADMIN");
        navCreatePageReq.setMessage("Open create exam page");
        assertEquals("/admin/exam/create", aiLlmClient.chat(navCreatePageReq).getNavigateTo());

        AiChatDtos.ChatRequest navPreviewReq = new AiChatDtos.ChatRequest();
        navPreviewReq.setRole("ADMIN");
        navPreviewReq.setMessage("Open student preview for Nav Test Exam");
        assertEquals("/exam/" + navExam.getUniqueLink(), aiLlmClient.chat(navPreviewReq).getNavigateTo());

        // Student cannot navigate to admin dashboard, but can navigate home
        var studentAdminNavDenied = toolExecutor.executeTool("STUDENT", "navigate_to_page",
                mapper.createObjectNode().put("destination", "dashboard"), studentCtx, changed, new ArrayList<>());
        assertTrue(studentAdminNavDenied.has("error"));

        AiChatDtos.ChatRequest studentHomeReq = new AiChatDtos.ChatRequest();
        studentHomeReq.setRole("STUDENT");
        studentHomeReq.setContext(studentCtx);
        studentHomeReq.setMessage("Go home");
        assertEquals("/", aiLlmClient.chat(studentHomeReq).getNavigateTo());
    }
}
