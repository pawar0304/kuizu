package com.kuizu.ai;

import com.kuizu.dto.ExamSummaryDto;
import com.kuizu.dto.ResultDetailDto;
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
import com.kuizu.service.ExamService;
import com.kuizu.service.QuestionService;
import com.kuizu.service.ResultService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class AiToolExecutor {

    @Autowired
    private ExamRepository examRepository;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ResultRepository resultRepository;

    @Autowired
    private StudentAnswerRepository studentAnswerRepository;

    @Autowired
    private ExamService examService;

    @Autowired
    private QuestionService questionService;

    @Autowired
    private ResultService resultService;

    private final ObjectMapper mapper = new ObjectMapper();

    private record ToolDef(String roleScope, String name, String description, Map<String, String[]> params, List<String> required) {}

    private static final List<ToolDef> TOOL_DEFS = List.of(
            new ToolDef("ADMIN", "list_exams",
                    "List all exams in Kuizu with their IDs, titles, descriptions, timer durations, statuses, unique links, question counts, and student submission counts.",
                    Map.of(), List.of()),
            new ToolDef("ADMIN", "create_exam",
                    "Create a new exam in the database with title, description, timer in minutes, and optional status (ACTIVE, DRAFT, CLOSED).",
                    Map.of(
                            "title", new String[]{"string", "Title of the exam"},
                            "description", new String[]{"string", "Description or instructions for the exam"},
                            "timerMinutes", new String[]{"integer", "Duration in minutes (e.g. 30)"},
                            "status", new String[]{"string", "Exam status: ACTIVE, DRAFT, or CLOSED (default ACTIVE)"}
                    ),
                    List.of("title")),
            new ToolDef("ADMIN", "update_exam_settings",
                    "Update an existing exam's timer duration, status (ACTIVE, DRAFT, CLOSED), title, or description.",
                    Map.of(
                            "examIdentifier", new String[]{"string", "Exam ID (e.g. '2') or title"},
                            "title", new String[]{"string", "New title (optional)"},
                            "description", new String[]{"string", "New description (optional)"},
                            "timerMinutes", new String[]{"integer", "New duration in minutes (optional)"},
                            "status", new String[]{"string", "New status: ACTIVE, DRAFT, or CLOSED (optional)"}
                    ),
                    List.of()),
            new ToolDef("ADMIN", "list_exam_questions",
                    "Retrieve all questions currently stored for a specific exam.",
                    Map.of("examIdentifier", new String[]{"string", "Exam ID or title"}),
                    List.of()),
            new ToolDef("ADMIN", "generate_questions",
                    "Generate and insert multiple-choice questions into the database for an exam. Provide either structured questions array or topic + count + difficulty.",
                    Map.of(
                            "examIdentifier", new String[]{"string", "Target exam ID or title"},
                            "topic", new String[]{"string", "Topic for the questions (e.g. 'React state management')"},
                            "count", new String[]{"integer", "Number of questions to generate (default 5)"},
                            "difficulty", new String[]{"string", "EASY, MEDIUM, or HARD"},
                            "questionsJson", new String[]{"string", "Optional JSON array of question objects with keys: text, option1, option2, option3, option4, correctAnswer, hint, topic, difficulty, explanation"}
                    ),
                    List.of("topic")),
            new ToolDef("ADMIN", "bulk_import_questions",
                    "Parse raw study notes or formatted Q&A text into structured quiz questions and save them to an exam in the database.",
                    Map.of(
                            "examIdentifier", new String[]{"string", "Target exam ID or title"},
                            "rawText", new String[]{"string", "Raw notes, bullet points, or Q&A text to parse"},
                            "questionsJson", new String[]{"string", "Optional pre-parsed JSON array of question objects"}
                    ),
                    List.of("rawText")),
            new ToolDef("ADMIN", "adjust_exam_difficulty",
                    "Review questions in an exam and adjust their difficulty (EASY, MEDIUM, HARD) and wording/hints in the database.",
                    Map.of(
                            "examIdentifier", new String[]{"string", "Exam ID or title"},
                            "targetDifficulty", new String[]{"string", "Target difficulty: EASY, MEDIUM, or HARD"},
                            "updatedQuestionsJson", new String[]{"string", "Optional JSON array of {id, text, option1, option2, option3, option4, correctAnswer, hint, difficulty, explanation}"}
                    ),
                    List.of("targetDifficulty")),
            new ToolDef("ADMIN", "get_exam_performance_summary",
                    "Query student results for an exam and calculate average score, average percentage, min/max, pass rate, and distribution.",
                    Map.of("examIdentifier", new String[]{"string", "Exam ID or title"}),
                    List.of()),
            new ToolDef("ADMIN", "get_exam_weak_questions",
                    "Analyze per-question student answers for an exam to identify which questions had the highest failure rates and common wrong options.",
                    Map.of("examIdentifier", new String[]{"string", "Exam ID or title"}),
                    List.of()),
            new ToolDef("ADMIN", "get_student_report",
                    "Look up a student by PRN and return their exam history, scores, percentages, missed questions, and weak areas.",
                    Map.of("prn", new String[]{"string", "Student PRN number (e.g. '12345')"}),
                    List.of("prn")),
            new ToolDef("STUDENT", "get_student_attempt_review",
                    "Retrieve a student's submitted quiz score and question-by-question breakdown (selected answer vs correct answer).",
                    Map.of("resultId", new String[]{"integer", "Result ID of the submission"}),
                    List.of()),
            new ToolDef("STUDENT", "explain_incorrect_answer",
                    "Explain why a student's chosen answer on a specific question (or all incorrect questions) was wrong and teach the concept.",
                    Map.of(
                            "resultId", new String[]{"integer", "Result ID of the submission"},
                            "questionNumber", new String[]{"integer", "1-based question number (optional; if omitted, explains all incorrect answers)"}
                    ),
                    List.of()),
            new ToolDef("STUDENT", "generate_study_plan",
                    "Analyze a student's quiz result and missed questions to build a personalized topic-by-topic study plan.",
                    Map.of("resultId", new String[]{"integer", "Result ID of the submission"}),
                    List.of()),
            new ToolDef("SHARED", "navigate_to_page",
                    "Automatically navigate the Kuizu web app UI to a specific page. Destinations for ADMIN: 'dashboard', 'create_exam', 'questions' (requires examIdentifier or active examId), 'results' (requires examIdentifier or active examId), 'student_preview' (opens the student registration link for an exam). Destinations for STUDENT: 'home', 'result'.",
                    Map.of(
                            "destination", new String[]{"string", "Target page: dashboard, create_exam, questions, results, student_preview, result, or home"},
                            "examIdentifier", new String[]{"string", "Exam ID or title when navigating to questions, results, or student_preview"}
                    ),
                    List.of("destination"))
    );

    public ArrayNode buildOpenAiTools(String role) {
        ArrayNode arr = mapper.createArrayNode();
        for (ToolDef def : TOOL_DEFS) {
            if (!isAllowed(role, def.roleScope())) continue;
            ObjectNode tool = mapper.createObjectNode();
            tool.put("type", "function");
            ObjectNode fn = tool.putObject("function");
            fn.put("name", def.name());
            fn.put("description", def.description());
            fn.set("parameters", buildParametersSchema(def));
            arr.add(tool);
        }
        return arr;
    }

    public ArrayNode buildGeminiTools(String role) {
        ArrayNode wrapper = mapper.createArrayNode();
        ObjectNode declObj = mapper.createObjectNode();
        ArrayNode decls = declObj.putArray("functionDeclarations");
        for (ToolDef def : TOOL_DEFS) {
            if (!isAllowed(role, def.roleScope())) continue;
            ObjectNode fn = mapper.createObjectNode();
            fn.put("name", def.name());
            fn.put("description", def.description());
            fn.set("parameters", buildParametersSchema(def));
            decls.add(fn);
        }
        wrapper.add(declObj);
        return wrapper;
    }

    private ObjectNode buildParametersSchema(ToolDef def) {
        ObjectNode schema = mapper.createObjectNode();
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        for (Map.Entry<String, String[]> entry : def.params().entrySet()) {
            ObjectNode p = props.putObject(entry.getKey());
            p.put("type", entry.getValue()[0]);
            p.put("description", entry.getValue()[1]);
        }
        if (!def.required().isEmpty()) {
            ArrayNode req = schema.putArray("required");
            def.required().forEach(req::add);
        }
        return schema;
    }

    private boolean isAllowed(String role, String scope) {
        if ("SHARED".equalsIgnoreCase(scope)) return true;
        if ("ADMIN".equalsIgnoreCase(role)) return true; // Admin can use all tools including previewing student review
        return "STUDENT".equalsIgnoreCase(scope);
    }

    public ObjectNode executeTool(
            String role,
            String toolName,
            JsonNode args,
            AiChatDtos.ChatContext context,
            AtomicBoolean dataChanged,
            List<AiChatDtos.ActionRecord> actionsExecuted
    ) {
        return executeTool(role, toolName, args, context, dataChanged, new AtomicReference<>(), actionsExecuted);
    }

    public ObjectNode executeTool(
            String role,
            String toolName,
            JsonNode args,
            AiChatDtos.ChatContext context,
            AtomicBoolean dataChanged,
            AtomicReference<String> navigateTo,
            List<AiChatDtos.ActionRecord> actionsExecuted
    ) {
        ObjectNode res = mapper.createObjectNode();
        Optional<ToolDef> defOpt = TOOL_DEFS.stream().filter(t -> t.name().equals(toolName)).findFirst();
        if (defOpt.isEmpty() || !isAllowed(role, defOpt.get().roleScope())) {
            res.put("error", "Tool '" + toolName + "' is not permitted for role " + role);
            actionsExecuted.add(new AiChatDtos.ActionRecord(toolName, "Permission denied", false));
            return res;
        }

        try {
            switch (toolName) {
                case "list_exams" -> res = handleListExams();
                case "create_exam" -> {
                    res = handleCreateExam(args);
                    if (!res.has("error")) dataChanged.set(true);
                }
                case "update_exam_settings" -> {
                    res = handleUpdateExamSettings(args, context);
                    if (!res.has("error")) dataChanged.set(true);
                }
                case "list_exam_questions" -> res = handleListExamQuestions(args, context);
                case "generate_questions" -> {
                    res = handleGenerateQuestions(args, context);
                    if (!res.has("error")) dataChanged.set(true);
                }
                case "bulk_import_questions" -> {
                    res = handleBulkImportQuestions(args, context);
                    if (!res.has("error")) dataChanged.set(true);
                }
                case "adjust_exam_difficulty" -> {
                    res = handleAdjustDifficulty(args, context);
                    if (!res.has("error")) dataChanged.set(true);
                }
                case "get_exam_performance_summary" -> res = handlePerformanceSummary(args, context);
                case "get_exam_weak_questions" -> res = handleWeakQuestions(args, context);
                case "get_student_report" -> res = handleStudentReport(args);
                case "get_student_attempt_review" -> res = handleStudentAttemptReview(args, context);
                case "explain_incorrect_answer" -> res = handleExplainIncorrectAnswer(args, context);
                case "generate_study_plan" -> res = handleGenerateStudyPlan(args, context);
                case "navigate_to_page" -> {
                    res = handleNavigateToPage(role, args, context);
                    if (!res.has("error") && res.has("navigateTo")) {
                        navigateTo.set(res.get("navigateTo").asText());
                    }
                }
                default -> res.put("error", "Unknown tool: " + toolName);
            }
            boolean ok = !res.has("error");
            String summary = res.has("summary") ? res.get("summary").asText() : (ok ? "Completed" : res.get("error").asText());
            actionsExecuted.add(new AiChatDtos.ActionRecord(toolName, summary, ok));
        } catch (Exception e) {
            res.put("error", e.getMessage());
            actionsExecuted.add(new AiChatDtos.ActionRecord(toolName, e.getMessage(), false));
        }
        return res;
    }

    // ==================== Tool Implementations ====================

    private ObjectNode handleListExams() {
        List<ExamSummaryDto> exams = examService.getAllExams();
        ObjectNode out = mapper.createObjectNode();
        ArrayNode arr = out.putArray("exams");
        for (ExamSummaryDto e : exams) {
            ObjectNode item = arr.addObject();
            item.put("id", e.getId());
            item.put("title", e.getTitle());
            item.put("description", e.getDescription() != null ? e.getDescription() : "");
            item.put("timerMinutes", e.getTimer());
            item.put("status", e.getStatus());
            item.put("uniqueLink", e.getUniqueLink());
            item.put("questionCount", e.getQuestionCount());
            item.put("studentCount", e.getStudentCount());
        }
        out.put("count", exams.size());
        out.put("summary", "Found " + exams.size() + " exam(s)");
        return out;
    }

    private ObjectNode handleCreateExam(JsonNode args) {
        String title = textArg(args, "title", "Untitled Exam");
        String description = textArg(args, "description", "");
        int timer = intArg(args, "timerMinutes", 30);
        String status = textArg(args, "status", "ACTIVE").toUpperCase();
        if (!Set.of("ACTIVE", "DRAFT", "CLOSED").contains(status)) {
            status = "ACTIVE";
        }

        Exam exam = new Exam();
        exam.setTitle(title);
        exam.setDescription(description);
        exam.setTimer(Math.max(1, timer));
        exam.setStatus(status);
        Exam saved = examService.createExam(exam);

        ObjectNode out = mapper.createObjectNode();
        out.put("examId", saved.getId());
        out.put("title", saved.getTitle());
        out.put("description", saved.getDescription() != null ? saved.getDescription() : "");
        out.put("timerMinutes", saved.getTimer());
        out.put("status", saved.getStatus());
        out.put("uniqueLink", saved.getUniqueLink());
        out.put("sharePath", "/exam/" + saved.getUniqueLink());
        out.put("manageQuestionsPath", "/admin/exam/" + saved.getId() + "/questions");
        out.put("summary", "Created exam '" + saved.getTitle() + "' (ID #" + saved.getId() + ", " + saved.getTimer() + " mins)");
        return out;
    }

    private ObjectNode handleUpdateExamSettings(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null);
        if (examOpt.isEmpty()) {
            return errorNode("Could not find the target exam. Please specify the exam ID or title.");
        }
        Exam exam = examOpt.get();
        Exam patch = new Exam();
        if (args.has("title") && !args.get("title").asText("").isBlank()) {
            patch.setTitle(args.get("title").asText());
        }
        if (args.has("description")) {
            patch.setDescription(args.get("description").asText());
        }
        if (args.has("timerMinutes") && args.get("timerMinutes").canConvertToInt()) {
            patch.setTimer(args.get("timerMinutes").asInt());
        }
        if (args.has("status") && !args.get("status").asText("").isBlank()) {
            String st = args.get("status").asText().toUpperCase();
            if (!Set.of("ACTIVE", "DRAFT", "CLOSED").contains(st)) {
                return errorNode("Invalid status '" + st + "'. Allowed values: ACTIVE, DRAFT, CLOSED.");
            }
            patch.setStatus(st);
        }

        Exam updated = examService.updateExam(exam.getId(), patch);
        ObjectNode out = mapper.createObjectNode();
        out.put("examId", updated.getId());
        out.put("title", updated.getTitle());
        out.put("description", updated.getDescription() != null ? updated.getDescription() : "");
        out.put("timerMinutes", updated.getTimer());
        out.put("status", updated.getStatus() != null ? updated.getStatus() : "ACTIVE");
        out.put("summary", "Updated exam '" + updated.getTitle() + "' (Timer: " + updated.getTimer() + " mins, Status: " + updated.getStatus() + ")");
        return out;
    }

    private ObjectNode handleListExamQuestions(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null);
        if (examOpt.isEmpty()) {
            return errorNode("Could not find the target exam. Please specify an exam ID or title.");
        }
        Exam exam = examOpt.get();
        List<Question> questions = questionRepository.findByExamId(exam.getId());
        ObjectNode out = mapper.createObjectNode();
        out.put("examId", exam.getId());
        out.put("examTitle", exam.getTitle());
        ArrayNode arr = out.putArray("questions");
        int idx = 1;
        for (Question q : questions) {
            ObjectNode qn = arr.addObject();
            qn.put("number", idx++);
            qn.put("id", q.getId());
            qn.put("text", q.getText());
            qn.put("option1", q.getOption1());
            qn.put("option2", q.getOption2());
            qn.put("option3", q.getOption3());
            qn.put("option4", q.getOption4());
            qn.put("correctAnswer", q.getCorrectAnswer());
            qn.put("hint", q.getHint() != null ? q.getHint() : "");
            qn.put("difficulty", q.getDifficulty() != null ? q.getDifficulty() : "MEDIUM");
            qn.put("topic", q.getTopic() != null ? q.getTopic() : "");
        }
        out.put("count", questions.size());
        out.put("summary", "Loaded " + questions.size() + " question(s) for '" + exam.getTitle() + "'");
        return out;
    }

    private ObjectNode handleGenerateQuestions(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveOrAutoExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null,
                textArg(args, "topic", "General Quiz"));
        if (examOpt.isEmpty()) {
            return errorNode("No exam found. Please create an exam first or specify an exam title/ID.");
        }
        Exam exam = examOpt.get();
        String topic = textArg(args, "topic", exam.getTitle());
        int count = Math.min(20, Math.max(1, intArg(args, "count", 5)));
        String difficulty = normalizeDifficulty(textArg(args, "difficulty", "MEDIUM"));

        List<Question> toSave = new ArrayList<>();
        String questionsJson = textArg(args, "questionsJson", null);
        if (questionsJson != null && !questionsJson.isBlank()) {
            toSave.addAll(parseQuestionsJsonArray(questionsJson, exam, topic, difficulty));
        }
        if (toSave.isEmpty()) {
            toSave.addAll(QuestionGeneratorLibrary.generateTopicQuestions(exam, topic, count, difficulty));
        }

        List<Question> saved = questionRepository.saveAll(toSave);
        ObjectNode out = mapper.createObjectNode();
        out.put("examId", exam.getId());
        out.put("examTitle", exam.getTitle());
        out.put("insertedCount", saved.size());
        out.put("topic", topic);
        out.put("difficulty", difficulty);
        ArrayNode arr = out.putArray("questions");
        for (Question q : saved) {
            ObjectNode qn = arr.addObject();
            qn.put("id", q.getId());
            qn.put("text", q.getText());
            qn.put("option1", q.getOption1());
            qn.put("option2", q.getOption2());
            qn.put("option3", q.getOption3());
            qn.put("option4", q.getOption4());
            qn.put("correctAnswer", q.getCorrectAnswer());
            qn.put("hint", q.getHint() != null ? q.getHint() : "");
            qn.put("difficulty", q.getDifficulty());
        }
        out.put("summary", "Generated & inserted " + saved.size() + " " + difficulty + " question(s) on '" + topic + "' into '" + exam.getTitle() + "'");
        return out;
    }

    private ObjectNode handleBulkImportQuestions(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveOrAutoExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null,
                "Imported Study Notes Quiz");
        if (examOpt.isEmpty()) {
            return errorNode("No exam found. Please create an exam first or specify an exam ID/title.");
        }
        Exam exam = examOpt.get();
        String rawText = textArg(args, "rawText", "");
        String questionsJson = textArg(args, "questionsJson", null);

        List<Question> parsed = new ArrayList<>();
        if (questionsJson != null && !questionsJson.isBlank()) {
            parsed.addAll(parseQuestionsJsonArray(questionsJson, exam, "Imported Notes", "MEDIUM"));
        }
        if (parsed.isEmpty()) {
            parsed.addAll(parseRawTextToQuestions(rawText, exam));
        }
        if (parsed.isEmpty()) {
            return errorNode("Could not extract any structured questions from the provided text. Try formatting lines with 'Q:', 'A)', 'B)', 'C)', 'D)', 'Answer:', or 'Topic: Definition' statements.");
        }

        List<Question> saved = questionRepository.saveAll(parsed);
        ObjectNode out = mapper.createObjectNode();
        out.put("examId", exam.getId());
        out.put("examTitle", exam.getTitle());
        out.put("importedCount", saved.size());
        ArrayNode arr = out.putArray("questions");
        for (Question q : saved) {
            ObjectNode qn = arr.addObject();
            qn.put("id", q.getId());
            qn.put("text", q.getText());
            qn.put("correctAnswer", q.getCorrectAnswer());
        }
        out.put("summary", "Imported " + saved.size() + " question(s) into '" + exam.getTitle() + "'");
        return out;
    }

    private ObjectNode handleAdjustDifficulty(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null);
        if (examOpt.isEmpty()) {
            return errorNode("Could not find the target exam. Please specify an exam ID or title.");
        }
        Exam exam = examOpt.get();
        String targetDiff = normalizeDifficulty(textArg(args, "targetDifficulty", "HARD"));
        List<Question> existing = questionRepository.findByExamId(exam.getId());
        if (existing.isEmpty()) {
            return errorNode("Exam '" + exam.getTitle() + "' has no questions yet to adjust.");
        }

        String updatedJson = textArg(args, "updatedQuestionsJson", null);
        int updatedCount = 0;

        if (updatedJson != null && !updatedJson.isBlank()) {
            try {
                JsonNode arr = mapper.readTree(updatedJson);
                if (arr.isArray()) {
                    Map<Long, Question> byId = existing.stream().collect(Collectors.toMap(Question::getId, q -> q));
                    for (JsonNode item : arr) {
                        Long id = item.has("id") ? item.get("id").asLong() : null;
                        Question q = id != null ? byId.get(id) : null;
                        if (q != null) {
                            if (item.has("text")) q.setText(item.get("text").asText());
                            if (item.has("option1")) q.setOption1(item.get("option1").asText());
                            if (item.has("option2")) q.setOption2(item.get("option2").asText());
                            if (item.has("option3")) q.setOption3(item.get("option3").asText());
                            if (item.has("option4")) q.setOption4(item.get("option4").asText());
                            if (item.has("correctAnswer")) q.setCorrectAnswer(item.get("correctAnswer").asText());
                            if (item.has("hint")) q.setHint(item.get("hint").asText());
                            if (item.has("explanation")) q.setExplanation(item.get("explanation").asText());
                            q.setDifficulty(targetDiff);
                            updatedCount++;
                        }
                    }
                }
            } catch (Exception ignored) {
                // Fall back to deterministic adjustment
            }
        }

        if (updatedCount == 0) {
            for (Question q : existing) {
                QuestionGeneratorLibrary.adjustQuestionDifficulty(q, targetDiff);
                updatedCount++;
            }
        }

        questionRepository.saveAll(existing);
        ObjectNode out = mapper.createObjectNode();
        out.put("examId", exam.getId());
        out.put("examTitle", exam.getTitle());
        out.put("targetDifficulty", targetDiff);
        out.put("updatedCount", updatedCount);
        ArrayNode arr = out.putArray("questions");
        for (Question q : existing) {
            ObjectNode qn = arr.addObject();
            qn.put("id", q.getId());
            qn.put("text", q.getText());
            qn.put("difficulty", q.getDifficulty());
            qn.put("hint", q.getHint() != null ? q.getHint() : "");
        }
        out.put("summary", "Adjusted " + updatedCount + " question(s) in '" + exam.getTitle() + "' to " + targetDiff + " difficulty");
        return out;
    }

    private ObjectNode handlePerformanceSummary(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null);
        if (examOpt.isEmpty()) {
            return errorNode("Could not find the exam. Specify the exam title or ID (e.g., Exam #1).");
        }
        Exam exam = examOpt.get();
        List<Result> results = resultRepository.findByExamId(exam.getId());
        int totalQuestions = questionRepository.countByExamId(exam.getId());

        ObjectNode out = mapper.createObjectNode();
        out.put("examId", exam.getId());
        out.put("examTitle", exam.getTitle());
        out.put("totalQuestions", totalQuestions);
        out.put("submissionCount", results.size());

        if (results.isEmpty()) {
            out.put("summary", "No students have submitted '" + exam.getTitle() + "' yet.");
            return out;
        }

        double avgPct = results.stream().mapToDouble(Result::getPercentage).average().orElse(0);
        double avgScore = results.stream().mapToInt(Result::getScore).average().orElse(0);
        double maxPct = results.stream().mapToDouble(Result::getPercentage).max().orElse(0);
        double minPct = results.stream().mapToDouble(Result::getPercentage).min().orElse(0);
        long passed = results.stream().filter(r -> r.getPercentage() >= 40.0).count();
        double passRate = (passed * 100.0) / results.size();

        out.put("averageScore", Math.round(avgScore * 100.0) / 100.0);
        out.put("averagePercentage", Math.round(avgPct * 100.0) / 100.0);
        out.put("highestPercentage", Math.round(maxPct * 100.0) / 100.0);
        out.put("lowestPercentage", Math.round(minPct * 100.0) / 100.0);
        out.put("passedCount", passed);
        out.put("passRate", Math.round(passRate * 100.0) / 100.0);

        ArrayNode topPerformers = out.putArray("students");
        results.stream()
                .sorted(Comparator.comparingDouble(Result::getPercentage).reversed())
                .limit(10)
                .forEach(r -> {
                    ObjectNode s = topPerformers.addObject();
                    s.put("name", r.getStudent().getName());
                    s.put("prn", r.getStudent().getPrn());
                    s.put("score", r.getScore());
                    s.put("percentage", Math.round(r.getPercentage() * 100.0) / 100.0);
                });

        out.put("summary", String.format("Analyzed %d submission(s) for '%s': avg %.1f%%, pass rate %.1f%%",
                results.size(), exam.getTitle(), avgPct, passRate));
        return out;
    }

    private ObjectNode handleWeakQuestions(JsonNode args, AiChatDtos.ChatContext context) {
        Optional<Exam> examOpt = resolveExam(textArg(args, "examIdentifier", null), context != null ? context.getExamId() : null);
        if (examOpt.isEmpty()) {
            return errorNode("Could not find the exam. Specify the exam title or ID (e.g., Exam #2).");
        }
        Exam exam = examOpt.get();
        List<StudentAnswer> allAnswers = studentAnswerRepository.findByResultExamId(exam.getId());
        List<Question> questions = questionRepository.findByExamId(exam.getId());

        ObjectNode out = mapper.createObjectNode();
        out.put("examId", exam.getId());
        out.put("examTitle", exam.getTitle());

        if (allAnswers.isEmpty()) {
            out.put("summary", "No per-question answer data recorded yet for '" + exam.getTitle() + "'.");
            out.putArray("weakQuestions");
            return out;
        }

        Map<Long, List<StudentAnswer>> byQuestion = allAnswers.stream()
                .collect(Collectors.groupingBy(sa -> sa.getQuestion().getId()));

        List<ObjectNode> stats = new ArrayList<>();
        for (int i = 0; i < questions.size(); i++) {
            Question q = questions.get(i);
            List<StudentAnswer> qAnswers = byQuestion.getOrDefault(q.getId(), List.of());
            if (qAnswers.isEmpty()) continue;

            long total = qAnswers.size();
            long wrong = qAnswers.stream().filter(a -> !a.isCorrect()).count();
            double failRate = (wrong * 100.0) / total;

            String commonWrong = qAnswers.stream()
                    .filter(a -> !a.isCorrect() && a.getSelectedAnswer() != null)
                    .collect(Collectors.groupingBy(StudentAnswer::getSelectedAnswer, Collectors.counting()))
                    .entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse("Skipped");

            ObjectNode node = mapper.createObjectNode();
            node.put("questionNumber", i + 1);
            node.put("questionId", q.getId());
            node.put("text", q.getText());
            node.put("topic", q.getTopic() != null ? q.getTopic() : "General");
            node.put("attempts", total);
            node.put("wrongCount", wrong);
            node.put("failureRatePercent", Math.round(failRate * 10.0) / 10.0);
            node.put("correctAnswer", q.getCorrectAnswer());
            node.put("mostCommonWrongAnswer", commonWrong);
            stats.add(node);
        }

        stats.sort((a, b) -> Double.compare(b.get("failureRatePercent").asDouble(), a.get("failureRatePercent").asDouble()));
        ArrayNode arr = out.putArray("weakQuestions");
        stats.forEach(arr::add);
        out.put("summary", "Analyzed " + stats.size() + " question(s) across " + allAnswers.size() + " answer(s) in '" + exam.getTitle() + "'");
        return out;
    }

    private ObjectNode handleStudentReport(JsonNode args) {
        String prn = textArg(args, "prn", "").trim();
        if (prn.isBlank()) {
            return errorNode("Please provide a student PRN (e.g. '12345').");
        }
        Optional<Student> studentOpt = studentRepository.findByPrn(prn);
        if (studentOpt.isEmpty()) {
            return errorNode("No student found with PRN '" + prn + "'.");
        }
        Student student = studentOpt.get();
        List<Result> results = resultRepository.findByStudentId(student.getId());
        List<StudentAnswer> answers = studentAnswerRepository.findByResultStudentId(student.getId());

        ObjectNode out = mapper.createObjectNode();
        out.put("studentId", student.getId());
        out.put("name", student.getName());
        out.put("prn", student.getPrn());
        out.put("examsTaken", results.size());

        double overallAvg = results.stream().mapToDouble(Result::getPercentage).average().orElse(0);
        out.put("averagePercentage", Math.round(overallAvg * 100.0) / 100.0);

        ArrayNode historyArr = out.putArray("examHistory");
        for (Result r : results) {
            ObjectNode h = historyArr.addObject();
            h.put("resultId", r.getId());
            h.put("examId", r.getExam().getId());
            h.put("examTitle", r.getExam().getTitle());
            h.put("score", r.getScore());
            h.put("totalQuestions", questionRepository.countByExamId(r.getExam().getId()));
            h.put("percentage", Math.round(r.getPercentage() * 100.0) / 100.0);
        }

        List<StudentAnswer> missed = answers.stream().filter(a -> !a.isCorrect()).toList();
        Map<String, Long> weakTopics = missed.stream()
                .collect(Collectors.groupingBy(
                        a -> a.getQuestion().getTopic() != null && !a.getQuestion().getTopic().isBlank()
                                ? a.getQuestion().getTopic()
                                : a.getResult().getExam().getTitle(),
                        Collectors.counting()));

        ArrayNode weakArr = out.putArray("weakAreas");
        weakTopics.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .forEach(e -> {
                    ObjectNode w = weakArr.addObject();
                    w.put("topic", e.getKey());
                    w.put("missedCount", e.getValue());
                });

        ArrayNode missedArr = out.putArray("missedQuestions");
        missed.stream().limit(15).forEach(a -> {
            ObjectNode m = missedArr.addObject();
            m.put("examTitle", a.getResult().getExam().getTitle());
            m.put("question", a.getQuestion().getText());
            m.put("studentAnswer", a.getSelectedAnswer() != null ? a.getSelectedAnswer() : "Not answered");
            m.put("correctAnswer", a.getQuestion().getCorrectAnswer());
        });

        out.put("summary", "Generated report for " + student.getName() + " (PRN " + student.getPrn() + "): " + results.size() + " exam(s), avg " + Math.round(overallAvg) + "%");
        return out;
    }

    private ObjectNode handleStudentAttemptReview(JsonNode args, AiChatDtos.ChatContext context) {
        Long resultId = resolveResultId(args, context);
        if (resultId == null) {
            return errorNode("No submitted quiz result found in your session.");
        }
        ResultDetailDto detail = resultService.getResultDetails(resultId);
        return buildResultDetailNode(detail, "Loaded quiz review for '" + detail.getResult().getExam().getTitle() + "'");
    }

    private ObjectNode handleExplainIncorrectAnswer(JsonNode args, AiChatDtos.ChatContext context) {
        Long resultId = resolveResultId(args, context);
        if (resultId == null) {
            return errorNode("No submitted quiz result found. Please submit a quiz first.");
        }
        ResultDetailDto detail = resultService.getResultDetails(resultId);
        Integer questionNumber = args.has("questionNumber") && args.get("questionNumber").canConvertToInt()
                ? args.get("questionNumber").asInt()
                : null;

        List<ResultDetailDto.AnswerReviewItem> targets = new ArrayList<>();
        for (ResultDetailDto.AnswerReviewItem item : detail.getAnswers()) {
            if (questionNumber != null) {
                if (item.getQuestionNumber() == questionNumber) {
                    targets.add(item);
                }
            } else if (!item.isCorrect()) {
                targets.add(item);
            }
        }

        ObjectNode out = mapper.createObjectNode();
        out.put("examTitle", detail.getResult().getExam().getTitle());
        out.put("score", detail.getResult().getScore());
        out.put("totalQuestions", detail.getTotalQuestions());
        ArrayNode arr = out.putArray("explanations");
        for (ResultDetailDto.AnswerReviewItem item : targets) {
            ObjectNode e = arr.addObject();
            e.put("questionNumber", item.getQuestionNumber());
            e.put("question", item.getText());
            e.put("topic", item.getTopic() != null ? item.getTopic() : detail.getResult().getExam().getTitle());
            e.put("yourAnswer", item.getSelectedAnswer() != null ? item.getSelectedAnswer() : "Not answered");
            e.put("correctAnswer", item.getCorrectAnswer());
            e.put("isCorrect", item.isCorrect());
            String explanation = item.getExplanation();
            if (explanation == null || explanation.isBlank()) {
                explanation = buildEducationalExplanation(item);
            }
            e.put("explanation", explanation);
            if (item.getHint() != null && !item.getHint().isBlank()) {
                e.put("hint", item.getHint());
            }
        }
        out.put("summary", "Prepared explanation for " + targets.size() + " question(s)");
        return out;
    }

    private ObjectNode handleGenerateStudyPlan(JsonNode args, AiChatDtos.ChatContext context) {
        Long resultId = resolveResultId(args, context);
        if (resultId == null) {
            return errorNode("No submitted quiz result found to base your study plan on.");
        }
        ResultDetailDto detail = resultService.getResultDetails(resultId);
        List<ResultDetailDto.AnswerReviewItem> wrongItems = detail.getAnswers().stream()
                .filter(a -> !a.isCorrect())
                .toList();

        ObjectNode out = mapper.createObjectNode();
        out.put("studentName", detail.getResult().getStudent().getName());
        out.put("examTitle", detail.getResult().getExam().getTitle());
        out.put("score", detail.getResult().getScore());
        out.put("totalQuestions", detail.getTotalQuestions());
        out.put("percentage", Math.round(detail.getResult().getPercentage() * 100.0) / 100.0);
        out.put("incorrectCount", wrongItems.size());

        Map<String, List<ResultDetailDto.AnswerReviewItem>> byTopic = wrongItems.stream()
                .collect(Collectors.groupingBy(item ->
                        item.getTopic() != null && !item.getTopic().isBlank()
                                ? item.getTopic()
                                : inferTopicFromQuestion(item.getText(), detail.getResult().getExam().getTitle())));

        ArrayNode modules = out.putArray("recommendedTopics");
        int priority = 1;
        for (Map.Entry<String, List<ResultDetailDto.AnswerReviewItem>> entry : byTopic.entrySet()) {
            ObjectNode mod = modules.addObject();
            mod.put("priority", priority++);
            mod.put("topic", entry.getKey());
            mod.put("missedQuestions", entry.getValue().size());
            ArrayNode focusPoints = mod.putArray("focusConcepts");
            for (ResultDetailDto.AnswerReviewItem item : entry.getValue()) {
                focusPoints.add("Q" + item.getQuestionNumber() + ": " + item.getText() + " (Correct: " + item.getCorrectAnswer() + ")");
            }
        }
        out.put("summary", "Built study plan covering " + byTopic.size() + " weak topic area(s) for " + detail.getResult().getStudent().getName());
        return out;
    }

    private ObjectNode handleNavigateToPage(String role, JsonNode args, AiChatDtos.ChatContext context) {
        String dest = textArg(args, "destination", "").trim().toLowerCase();
        String examIdentifier = textArg(args, "examIdentifier", null);
        Long contextExamId = context != null ? context.getExamId() : null;

        ObjectNode out = mapper.createObjectNode();
        String path;
        String label;

        if ("STUDENT".equalsIgnoreCase(role)) {
            switch (dest) {
                case "result", "results" -> {
                    path = "/exam/result";
                    label = "Quiz Result";
                }
                case "home", "exit" -> {
                    path = "/";
                    label = "Home";
                }
                case "exam", "student_preview" -> {
                    if (context != null && context.getUniqueLink() != null && !context.getUniqueLink().isBlank()) {
                        path = "/exam/" + context.getUniqueLink();
                        label = "Exam Registration";
                    } else {
                        return errorNode("No exam link available in your current session.");
                    }
                }
                default -> {
                    return errorNode("Students can only navigate to 'result' or 'home'.");
                }
            }
            out.put("navigateTo", path);
            out.put("label", label);
            out.put("summary", "Navigated to " + label + " (" + path + ")");
            return out;
        }

        switch (dest) {
            case "dashboard", "home" -> {
                path = "/admin/dashboard";
                label = "Admin Dashboard";
            }
            case "create_exam", "create", "new_exam" -> {
                path = "/admin/exam/create";
                label = "Create Exam";
            }
            case "questions", "question_manager", "manage_questions" -> {
                Optional<Exam> examOpt = resolveExam(examIdentifier, contextExamId);
                if (examOpt.isEmpty()) {
                    List<Exam> all = examRepository.findAll();
                    if (all.size() == 1) examOpt = Optional.of(all.get(0));
                }
                if (examOpt.isEmpty()) {
                    return errorNode("Please specify which exam's questions to open (e.g., 'Open questions for Exam #1').");
                }
                Exam exam = examOpt.get();
                path = "/admin/exam/" + exam.getId() + "/questions";
                label = exam.getTitle() + " Questions";
                out.put("examId", exam.getId());
                out.put("examTitle", exam.getTitle());
            }
            case "results", "result", "analytics" -> {
                Optional<Exam> examOpt = resolveExam(examIdentifier, contextExamId);
                if (examOpt.isEmpty()) {
                    List<Exam> all = examRepository.findAll();
                    if (all.size() == 1) examOpt = Optional.of(all.get(0));
                }
                if (examOpt.isEmpty()) {
                    return errorNode("Please specify which exam's results to open (e.g., 'Open results for Exam #1').");
                }
                Exam exam = examOpt.get();
                path = "/admin/results/" + exam.getId();
                label = exam.getTitle() + " Results";
                out.put("examId", exam.getId());
                out.put("examTitle", exam.getTitle());
            }
            case "student_preview", "exam_link", "preview", "quiz" -> {
                Optional<Exam> examOpt = resolveExam(examIdentifier, contextExamId);
                if (examOpt.isEmpty()) {
                    List<Exam> all = examRepository.findAll();
                    if (all.size() == 1) examOpt = Optional.of(all.get(0));
                }
                if (examOpt.isEmpty()) {
                    return errorNode("Please specify which exam link to open.");
                }
                Exam exam = examOpt.get();
                path = "/exam/" + exam.getUniqueLink();
                label = exam.getTitle() + " (Student Entry)";
                out.put("examId", exam.getId());
                out.put("examTitle", exam.getTitle());
            }
            default -> {
                return errorNode("Unknown destination '" + dest + "'. Supported: dashboard, create_exam, questions, results, student_preview.");
            }
        }

        out.put("navigateTo", path);
        out.put("label", label);
        out.put("summary", "Navigated to " + label + " (" + path + ")");
        return out;
    }

    // ==================== Helpers ====================

    private ObjectNode buildResultDetailNode(ResultDetailDto detail, String summary) {
        ObjectNode out = mapper.createObjectNode();
        out.put("resultId", detail.getResult().getId());
        out.put("examTitle", detail.getResult().getExam().getTitle());
        out.put("studentName", detail.getResult().getStudent().getName());
        out.put("prn", detail.getResult().getStudent().getPrn());
        out.put("score", detail.getResult().getScore());
        out.put("totalQuestions", detail.getTotalQuestions());
        out.put("percentage", Math.round(detail.getResult().getPercentage() * 100.0) / 100.0);
        ArrayNode arr = out.putArray("answers");
        for (ResultDetailDto.AnswerReviewItem item : detail.getAnswers()) {
            ObjectNode a = arr.addObject();
            a.put("questionNumber", item.getQuestionNumber());
            a.put("question", item.getText());
            a.put("yourAnswer", item.getSelectedAnswer() != null ? item.getSelectedAnswer() : "Not answered");
            a.put("correctAnswer", item.getCorrectAnswer());
            a.put("correct", item.isCorrect());
            a.put("hint", item.getHint() != null ? item.getHint() : "");
            a.put("explanation", item.getExplanation() != null ? item.getExplanation() : "");
        }
        out.put("summary", summary);
        return out;
    }

    private Long resolveResultId(JsonNode args, AiChatDtos.ChatContext context) {
        if (args != null && args.has("resultId") && args.get("resultId").canConvertToLong()) {
            return args.get("resultId").asLong();
        }
        if (context != null && context.getResultId() != null) {
            return context.getResultId();
        }
        if (context != null && context.getStudentId() != null) {
            List<Result> list = resultRepository.findByStudentId(context.getStudentId());
            if (!list.isEmpty()) {
                return list.get(list.size() - 1).getId();
            }
        }
        return null;
    }

    public Optional<Exam> resolveExam(String examIdentifier, Long contextExamId) {
        if (examIdentifier != null && !examIdentifier.isBlank()) {
            String cleaned = examIdentifier.trim();
            Matcher m = Pattern.compile("(?:exam\\s*#?|#)(\\d+)", Pattern.CASE_INSENSITIVE).matcher(cleaned);
            if (m.find()) {
                Long id = Long.parseLong(m.group(1));
                Optional<Exam> byId = examRepository.findById(id);
                if (byId.isPresent()) return byId;
            }
            if (cleaned.matches("\\d+")) {
                Optional<Exam> byId = examRepository.findById(Long.parseLong(cleaned));
                if (byId.isPresent()) return byId;
            }
            List<Exam> byTitle = examRepository.findByTitleContainingIgnoreCase(cleaned);
            if (!byTitle.isEmpty()) return Optional.of(byTitle.get(0));

            // Fuzzy token match across all exams
            String lower = cleaned.toLowerCase();
            List<Exam> all = examRepository.findAll();
            for (Exam e : all) {
                if (e.getTitle() != null && (lower.contains(e.getTitle().toLowerCase()) || e.getTitle().toLowerCase().contains(lower))) {
                    return Optional.of(e);
                }
            }
        }
        if (contextExamId != null) {
            return examRepository.findById(contextExamId);
        }
        return Optional.empty();
    }

    private Optional<Exam> resolveOrAutoExam(String examIdentifier, Long contextExamId, String fallbackTitle) {
        Optional<Exam> resolved = resolveExam(examIdentifier, contextExamId);
        if (resolved.isPresent()) return resolved;
        List<Exam> all = examRepository.findAll();
        if (all.size() == 1) {
            return Optional.of(all.get(0));
        }
        if (!all.isEmpty()) {
            return Optional.of(all.get(all.size() - 1));
        }
        // Auto-create an exam if DB has zero exams yet so first-time users immediately succeed
        Exam created = new Exam();
        created.setTitle(fallbackTitle != null && !fallbackTitle.isBlank() ? fallbackTitle : "AI Generated Quiz");
        created.setDescription("Created automatically by Kuizu AI Assistant");
        created.setTimer(20);
        created.setStatus("ACTIVE");
        return Optional.of(examService.createExam(created));
    }

    private List<Question> parseQuestionsJsonArray(String json, Exam exam, String defaultTopic, String defaultDiff) {
        List<Question> list = new ArrayList<>();
        try {
            JsonNode arr = mapper.readTree(json);
            if (arr.isArray()) {
                for (JsonNode n : arr) {
                    Question q = new Question();
                    q.setExam(exam);
                    q.setType("MCQ");
                    q.setText(textArg(n, "text", ""));
                    q.setOption1(textArg(n, "option1", "Option A"));
                    q.setOption2(textArg(n, "option2", "Option B"));
                    q.setOption3(textArg(n, "option3", "Option C"));
                    q.setOption4(textArg(n, "option4", "Option D"));
                    String correct = textArg(n, "correctAnswer", q.getOption1());
                    if (!List.of(q.getOption1(), q.getOption2(), q.getOption3(), q.getOption4()).contains(correct)) {
                        correct = q.getOption1();
                    }
                    q.setCorrectAnswer(correct);
                    q.setHint(textArg(n, "hint", ""));
                    q.setTopic(textArg(n, "topic", defaultTopic));
                    q.setDifficulty(normalizeDifficulty(textArg(n, "difficulty", defaultDiff)));
                    q.setExplanation(textArg(n, "explanation", ""));
                    if (!q.getText().isBlank()) {
                        list.add(q);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private List<Question> parseRawTextToQuestions(String rawText, Exam exam) {
        List<Question> list = new ArrayList<>();
        if (rawText == null || rawText.isBlank()) return list;

        // 1) Try structured Q&A block parsing: lines with Q1/1./Question followed by A)/B)/C)/D) and Answer:
        String[] blocks = rawText.split("(?m)(?=^(?:Q\\d+[:.)]|\\d+[.)]|Question\\s*\\d*[:.]))");
        for (String block : blocks) {
            String trimmed = block.trim();
            if (trimmed.isEmpty()) continue;
            List<String> lines = Arrays.stream(trimmed.split("\\r?\\n"))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            if (lines.size() >= 5) {
                String qText = lines.get(0).replaceFirst("^(?:Q\\d+[:.)]|\\d+[.)]|Question\\s*\\d*[:.])\\s*", "").trim();
                List<String> opts = new ArrayList<>();
                String answerHint = null;
                String hintText = "";
                for (int i = 1; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (line.matches("(?i)^(?:answer|ans|correct(?:\\s*answer)?)\\s*[:\\-].*")) {
                        answerHint = line.replaceFirst("(?i)^(?:answer|ans|correct(?:\\s*answer)?)\\s*[:\\-]\\s*", "").trim();
                    } else if (line.matches("(?i)^hint\\s*[:\\-].*")) {
                        hintText = line.replaceFirst("(?i)^hint\\s*[:\\-]\\s*", "").trim();
                    } else if (line.matches("^[A-Da-d1-4][).:\\-]\\s+.*")) {
                        opts.add(line.replaceFirst("^[A-Da-d1-4][).:\\-]\\s+", "").trim());
                    }
                }
                if (opts.size() >= 2 && !qText.isBlank()) {
                    while (opts.size() < 4) opts.add("None of the above");
                    String correct = resolveAnswerChoice(opts, answerHint);
                    Question q = new Question();
                    q.setExam(exam);
                    q.setType("MCQ");
                    q.setText(qText);
                    q.setOption1(opts.get(0));
                    q.setOption2(opts.get(1));
                    q.setOption3(opts.get(2));
                    q.setOption4(opts.get(3));
                    q.setCorrectAnswer(correct);
                    q.setHint(hintText);
                    q.setDifficulty("MEDIUM");
                    q.setTopic(exam.getTitle());
                    q.setExplanation("The correct answer is '" + correct + "' based on the imported study material.");
                    list.add(q);
                }
            }
        }
        if (!list.isEmpty()) return list;

        // 2) Try pipe-separated lines: Question | Opt1 | Opt2 | Opt3 | Opt4 | Answer
        for (String line : rawText.split("\\r?\\n")) {
            if (line.contains("|")) {
                String[] parts = line.split("\\|");
                if (parts.length >= 6) {
                    Question q = new Question();
                    q.setExam(exam);
                    q.setType("MCQ");
                    q.setText(parts[0].trim());
                    q.setOption1(parts[1].trim());
                    q.setOption2(parts[2].trim());
                    q.setOption3(parts[3].trim());
                    q.setOption4(parts[4].trim());
                    List<String> opts = List.of(q.getOption1(), q.getOption2(), q.getOption3(), q.getOption4());
                    q.setCorrectAnswer(resolveAnswerChoice(opts, parts[5].trim()));
                    q.setDifficulty("MEDIUM");
                    q.setTopic(exam.getTitle());
                    list.add(q);
                }
            }
        }
        if (!list.isEmpty()) return list;

        // 3) Smart study notes parser: extract "Term: Explanation" or "Subject is/are/uses ..." facts
        List<String[]> facts = new ArrayList<>();
        for (String rawLine : rawText.split("\\r?\\n|(?<=[.!?])\\s+")) {
            String line = rawLine.replaceFirst("^[-*•]\\s*", "").trim();
            if (line.length() < 12) continue;
            if (line.matches("(?i)^(?:bulk\\s+import|import\\s+these|parse\\s+these|notes?\\s*:).*")) continue;

            Matcher colonMatch = Pattern.compile("^([^:]{2,55}):\\s+(.{6,})$").matcher(line);
            if (colonMatch.find()) {
                facts.add(new String[]{colonMatch.group(1).trim(), colonMatch.group(2).trim()});
                continue;
            }
            Matcher verbMatch = Pattern.compile("^([A-Za-z0-9_+#.\\-/ ]{2,45})\\s+(?:is|are|refers to|means|enables|handles|uses)\\s+(.{6,})$", Pattern.CASE_INSENSITIVE).matcher(line);
            if (verbMatch.find()) {
                facts.add(new String[]{verbMatch.group(1).trim(), verbMatch.group(2).replaceFirst("[.!?]$", "").trim()});
            }
        }

        if (!facts.isEmpty()) {
            List<String> fallbackDistractors = List.of(
                    "Direct DOM mutation without reconciliation",
                    "Synchronous blocking database locks on the UI thread",
                    "Static compile-time memory deallocation",
                    "Unencrypted plaintext session broadcasting"
            );
            for (int i = 0; i < facts.size(); i++) {
                String term = facts.get(i)[0];
                String def = facts.get(i)[1];
                List<String> opts = new ArrayList<>();
                opts.add(def);
                for (int j = 0; j < facts.size() && opts.size() < 4; j++) {
                    if (j != i && !opts.contains(facts.get(j)[1])) {
                        opts.add(facts.get(j)[1]);
                    }
                }
                for (String d : fallbackDistractors) {
                    if (opts.size() >= 4) break;
                    if (!opts.contains(d)) opts.add(d);
                }
                Collections.shuffle(opts, new Random(term.hashCode() + i));
                Question q = new Question();
                q.setExam(exam);
                q.setType("MCQ");
                q.setText("According to the study notes, which statement best describes " + term + "?");
                q.setOption1(opts.get(0));
                q.setOption2(opts.get(1));
                q.setOption3(opts.get(2));
                q.setOption4(opts.get(3));
                q.setCorrectAnswer(def);
                q.setHint("Review the core definition of " + term + ".");
                q.setTopic(term);
                q.setDifficulty("MEDIUM");
                q.setExplanation(term + " — " + def + ".");
                list.add(q);
            }
        }

        return list;
    }

    private String resolveAnswerChoice(List<String> opts, String answerHint) {
        if (answerHint == null || answerHint.isBlank()) return opts.get(0);
        String clean = answerHint.trim();
        for (String opt : opts) {
            if (opt.equalsIgnoreCase(clean)) return opt;
        }
        String letter = clean.replaceAll("[^A-Da-d1-4]", "").toUpperCase();
        return switch (letter) {
            case "A", "1" -> opts.get(0);
            case "B", "2" -> opts.get(1);
            case "C", "3" -> opts.get(2);
            case "D", "4" -> opts.get(3);
            default -> opts.get(0);
        };
    }

    private String buildEducationalExplanation(ResultDetailDto.AnswerReviewItem item) {
        if (item.isCorrect()) {
            return "Great job! You selected '" + item.getCorrectAnswer() + "', which is the correct answer for this concept.";
        }
        String chosen = item.getSelectedAnswer() != null ? "'" + item.getSelectedAnswer() + "'" : "no answer";
        StringBuilder sb = new StringBuilder();
        sb.append("You chose ").append(chosen).append(", whereas the correct answer is '")
                .append(item.getCorrectAnswer()).append("'. ");
        if (item.getHint() != null && !item.getHint().isBlank()) {
            sb.append("Key concept hint: ").append(item.getHint()).append(" ");
        }
        sb.append("Review why '").append(item.getCorrectAnswer())
                .append("' directly satisfies the question stem rather than the distractor option.");
        return sb.toString();
    }

    private String inferTopicFromQuestion(String text, String examTitle) {
        if (text == null) return examTitle != null ? examTitle : "Core Concepts";
        String lower = text.toLowerCase();
        if (lower.contains("state") || lower.contains("usestate") || lower.contains("reducer") || lower.contains("context")) return "React State Management";
        if (lower.contains("hook") || lower.contains("useeffect")) return "React Hooks & Lifecycle";
        if (lower.contains("spring") || lower.contains("bean") || lower.contains("autowired") || lower.contains("rest")) return "Spring Boot Architecture";
        if (lower.contains("grid") || lower.contains("flex") || lower.contains("css")) return "CSS Layout & Grid";
        if (lower.contains("sql") || lower.contains("join") || lower.contains("index") || lower.contains("database")) return "Database & SQL";
        return examTitle != null && !examTitle.isBlank() ? examTitle : "Core Concepts";
    }

    private String normalizeDifficulty(String diff) {
        if (diff == null) return "MEDIUM";
        String up = diff.trim().toUpperCase();
        if (up.contains("HARD") || up.contains("DIFFICULT") || up.contains("ADVANCE")) return "HARD";
        if (up.contains("EASY") || up.contains("SIMPLE") || up.contains("BEGINNER")) return "EASY";
        return "MEDIUM";
    }

    private ObjectNode errorNode(String msg) {
        ObjectNode node = mapper.createObjectNode();
        node.put("error", msg);
        return node;
    }

    private String textArg(JsonNode args, String key, String defaultVal) {
        if (args != null && args.has(key) && !args.get(key).isNull()) {
            return args.get(key).asText(defaultVal);
        }
        return defaultVal;
    }

    private int intArg(JsonNode args, String key, int defaultVal) {
        if (args != null && args.has(key) && args.get(key).canConvertToInt()) {
            return args.get(key).asInt(defaultVal);
        }
        return defaultVal;
    }
}
