package com.kuizu.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Built-in deterministic intent router and formatter backed by AiToolExecutor.
 * Ensures every capability in mcp-server.md works out-of-the-box without requiring an external API key.
 */
@Service
public class AiLocalFallbackService {

    @Autowired
    private AiToolExecutor toolExecutor;

    private final ObjectMapper mapper = new ObjectMapper();

    public AiChatDtos.ChatResponse handle(AiChatDtos.ChatRequest request) {
        String role = request.getRole() != null ? request.getRole().toUpperCase() : "ADMIN";
        String msg = request.getMessage() != null ? request.getMessage().trim() : "";
        String lower = msg.toLowerCase();

        AtomicBoolean dataChanged = new AtomicBoolean(false);
        AtomicReference<String> navigateTo = new AtomicReference<>();
        List<AiChatDtos.ActionRecord> actions = new ArrayList<>();

        String reply;
        List<String> followUps;

        if ("STUDENT".equals(role)) {
            ResultBundle res = handleStudentIntent(msg, lower, request.getContext(), dataChanged, navigateTo, actions);
            reply = res.reply;
            followUps = res.followUps;
        } else {
            ResultBundle res = handleAdminIntent(msg, lower, request.getContext(), dataChanged, navigateTo, actions);
            reply = res.reply;
            followUps = res.followUps;
        }

        return new AiChatDtos.ChatResponse(reply, "LOCAL", dataChanged.get(), navigateTo.get(), actions, followUps);
    }

    private record ResultBundle(String reply, List<String> followUps) {}

    private ResultBundle handleStudentIntent(
            String msg,
            String lower,
            AiChatDtos.ChatContext context,
            AtomicBoolean dataChanged,
            AtomicReference<String> navigateTo,
            List<AiChatDtos.ActionRecord> actions
    ) {
        if (lower.contains("go home") || lower.contains("exit") || lower.contains("navigate home") || lower.contains("take me home")) {
            ObjectNode args = mapper.createObjectNode().put("destination", "home");
            ObjectNode out = toolExecutor.executeTool("STUDENT", "navigate_to_page", args, context, dataChanged, navigateTo, actions);
            return new ResultBundle(formatNavigation(out), List.of());
        }
        if (lower.contains("study plan") || lower.contains("what should i study") || lower.contains("review plan") || lower.contains("prepare")) {
            ObjectNode args = mapper.createObjectNode();
            ObjectNode out = toolExecutor.executeTool("STUDENT", "generate_study_plan", args, context, dataChanged, actions);
            return new ResultBundle(formatStudyPlan(out), List.of(
                    "Explain my incorrect answers",
                    "Show my full quiz review"
            ));
        }

        if (lower.contains("explain") || lower.contains("why") || lower.contains("wrong") || lower.contains("incorrect") || lower.contains("mistake")) {
            ObjectNode args = mapper.createObjectNode();
            Matcher qNum = Pattern.compile("(?:question|q)\\s*#?(\\d+)", Pattern.CASE_INSENSITIVE).matcher(msg);
            if (qNum.find()) {
                args.put("questionNumber", Integer.parseInt(qNum.group(1)));
            }
            ObjectNode out = toolExecutor.executeTool("STUDENT", "explain_incorrect_answer", args, context, dataChanged, actions);
            return new ResultBundle(formatExplanations(out), List.of(
                    "Build a personalized study plan for me",
                    "Show my full quiz breakdown"
            ));
        }

        // Default or review request
        ObjectNode out = toolExecutor.executeTool("STUDENT", "get_student_attempt_review", mapper.createObjectNode(), context, dataChanged, actions);
        if (out.has("error")) {
            return new ResultBundle(
                    "Hi! I'm your **Kuizu Study Coach**. Submit a quiz first, and then ask me to:\n" +
                    "- **Explain incorrect answers** (e.g., *\"Why was question 2 wrong?\"*)\n" +
                    "- **Build a personalized study plan** based on your quiz results",
                    List.of("Explain my incorrect answers", "Generate my personalized study plan")
            );
        }
        return new ResultBundle(formatStudentReview(out), List.of(
                "Explain all my incorrect answers",
                "Generate a personalized study plan"
        ));
    }

    private ResultBundle handleAdminIntent(
            String msg,
            String lower,
            AiChatDtos.ChatContext context,
            AtomicBoolean dataChanged,
            AtomicReference<String> navigateTo,
            List<AiChatDtos.ActionRecord> actions
    ) {
        boolean wantsNavigation = isNavigationIntent(lower);
        boolean hasExamCreationDetails = msg.contains("'") || msg.contains("\"")
                || Pattern.compile("\\d+\\s*(?:min|minute|minutes)", Pattern.CASE_INSENSITIVE).matcher(msg).find();

        // 0. Pure navigation intents (e.g. "Open Exam #2 questions", "Go to dashboard", "Open create exam page")
        if (wantsNavigation && (!lower.contains("create") || !hasExamCreationDetails) && !lower.contains("generate") && !lower.contains("import")) {
            ObjectNode navArgs = buildNavigationArgs(msg, lower);
            if (navArgs != null) {
                ObjectNode out = toolExecutor.executeTool("ADMIN", "navigate_to_page", navArgs, context, dataChanged, navigateTo, actions);
                return new ResultBundle(formatNavigation(out), List.of(
                        "Go back to dashboard",
                        "List all exams"
                ));
            }
        }
        // 1. Bulk import raw text / study notes
        if (lower.contains("bulk import") || lower.contains("import") || looksLikeBulkQuestions(msg)) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);
            args.put("rawText", msg);
            ObjectNode out = toolExecutor.executeTool("ADMIN", "bulk_import_questions", args, context, dataChanged, actions);
            return new ResultBundle(formatBulkImport(out), List.of(
                    "List questions in this exam",
                    "Make these questions harder"
            ));
        }

        // 2. Create exam
        if (lower.contains("create") && lower.contains("exam")) {
            ObjectNode args = mapper.createObjectNode();
            String title = extractQuoted(msg, "title", "titled", "called", "named");
            if (title == null) {
                title = msg.replaceFirst("(?i).*?exam\\s+(?:about|on|for)?\\s*", "").replaceAll("(?i)\\s+with\\s+.*", "").trim();
                if (title.isBlank() || title.length() > 60) title = "New AI Exam";
            }
            String desc = extractQuotedAfterKeyword(msg, "description");
            int timer = extractTimerMinutes(msg, 30);
            args.put("title", title);
            if (desc != null) args.put("description", desc);
            args.put("timerMinutes", timer);
            if (lower.contains("draft")) args.put("status", "DRAFT");
            else if (lower.contains("closed")) args.put("status", "CLOSED");
            else args.put("status", "ACTIVE");

            ObjectNode out = toolExecutor.executeTool("ADMIN", "create_exam", args, context, dataChanged, navigateTo, actions);
            if (!out.has("error") && (wantsNavigation || lower.contains("add question"))) {
                ObjectNode navArgs = mapper.createObjectNode()
                        .put("destination", lower.contains("result") ? "results" : "questions")
                        .put("examIdentifier", out.get("examId").asText());
                toolExecutor.executeTool("ADMIN", "navigate_to_page", navArgs, context, dataChanged, navigateTo, actions);
            }
            return new ResultBundle(formatExamCreated(out, navigateTo.get()), List.of(
                    "Generate 5 questions for '" + out.path("title").asText(title) + "'",
                    "Open questions for '" + out.path("title").asText(title) + "'",
                    "List all exams"
            ));
        }

        // 3. Update exam timer or status
        if ((lower.contains("update") || lower.contains("change") || lower.contains("set") || lower.contains("modify") || lower.contains("extend") || lower.contains("close") || lower.contains("activate"))
                && (lower.contains("timer") || lower.contains("minute") || lower.contains("min") || lower.contains("duration") || lower.contains("status") || lower.contains("draft") || lower.contains("closed") || lower.contains("active"))) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);

            Matcher tm = Pattern.compile("(\\d+)\\s*(?:min|minute|minutes)", Pattern.CASE_INSENSITIVE).matcher(msg);
            if (tm.find()) {
                args.put("timerMinutes", Integer.parseInt(tm.group(1)));
            }
            if (lower.contains("draft")) args.put("status", "DRAFT");
            else if (lower.contains("close") || lower.contains("closed")) args.put("status", "CLOSED");
            else if (lower.contains("active") || lower.contains("activate") || lower.contains("open")) args.put("status", "ACTIVE");

            ObjectNode out = toolExecutor.executeTool("ADMIN", "update_exam_settings", args, context, dataChanged, actions);
            return new ResultBundle(formatExamUpdated(out), List.of(
                    "List all exams",
                    "How did the class perform on this exam?"
            ));
        }

        // 4. Difficulty adjustment
        if (lower.contains("harder") || lower.contains("easier") || lower.contains("difficulty") || lower.contains("simplify") || lower.contains("challenging")) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);
            String diff = "HARD";
            if (lower.contains("easy") || lower.contains("easier") || lower.contains("simplify")) diff = "EASY";
            else if (lower.contains("medium") || lower.contains("moderate")) diff = "MEDIUM";
            args.put("targetDifficulty", diff);

            ObjectNode out = toolExecutor.executeTool("ADMIN", "adjust_exam_difficulty", args, context, dataChanged, actions);
            return new ResultBundle(formatDifficultyAdjusted(out), List.of(
                    "List questions in this exam",
                    "Make questions easier"
            ));
        }

        // 5. Generate questions
        if (lower.contains("generate") || lower.contains("create question") || lower.contains("add question") || (lower.contains("question") && lower.contains("about"))) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);

            int count = 5;
            Matcher cm = Pattern.compile("(\\d+)\\s+(?:multiple[- ]choice\\s+|mcq\\s+)?questions?", Pattern.CASE_INSENSITIVE).matcher(msg);
            if (cm.find()) count = Integer.parseInt(cm.group(1));

            String topic = extractTopic(msg);
            String diff = lower.contains("hard") ? "HARD" : (lower.contains("easy") ? "EASY" : "MEDIUM");
            args.put("topic", topic);
            args.put("count", count);
            args.put("difficulty", diff);

            ObjectNode out = toolExecutor.executeTool("ADMIN", "generate_questions", args, context, dataChanged, actions);
            return new ResultBundle(formatGeneratedQuestions(out), List.of(
                    "Make these questions harder",
                    "Show all questions in this exam"
            ));
        }

        // 6. Individual student report by PRN
        Matcher prnMatcher = Pattern.compile("(?:prn\\s*[:#]?\\s*|student\\s+)([A-Za-z0-9_-]{3,})", Pattern.CASE_INSENSITIVE).matcher(msg);
        if (lower.contains("prn") || (lower.contains("student") && (lower.contains("report") || lower.contains("history") || lower.contains("weak")) && prnMatcher.find())) {
            String prn = null;
            Matcher m2 = Pattern.compile("prn\\s*[:#]?\\s*([A-Za-z0-9_-]+)", Pattern.CASE_INSENSITIVE).matcher(msg);
            if (m2.find()) prn = m2.group(1);
            if (prn != null) {
                ObjectNode args = mapper.createObjectNode();
                args.put("prn", prn);
                ObjectNode out = toolExecutor.executeTool("ADMIN", "get_student_report", args, context, dataChanged, actions);
                return new ResultBundle(formatStudentReport(out), List.of(
                        "Show performance summary for this exam",
                        "Which questions did students struggle with?"
                ));
            }
        }

        // 7. Weak questions / struggle breakdown
        if (lower.contains("struggle") || lower.contains("weak") || lower.contains("hardest") || lower.contains("failure rate") || lower.contains("missed")) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);
            ObjectNode out = toolExecutor.executeTool("ADMIN", "get_exam_weak_questions", args, context, dataChanged, actions);
            return new ResultBundle(formatWeakQuestions(out), List.of(
                    "Show overall class performance summary",
                    "Make the exam questions easier"
            ));
        }

        // 8. Performance summary
        if (lower.contains("perform") || lower.contains("average") || lower.contains("summary") || lower.contains("analytics") || lower.contains("grade") || lower.contains("score") || lower.contains("result")) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);
            ObjectNode out = toolExecutor.executeTool("ADMIN", "get_exam_performance_summary", args, context, dataChanged, actions);
            return new ResultBundle(formatPerformanceSummary(out), List.of(
                    "Which questions did students struggle with the most?",
                    "List all exams"
            ));
        }

        // 9. List questions
        if (lower.contains("question") && (lower.contains("list") || lower.contains("show") || lower.contains("view"))) {
            ObjectNode args = mapper.createObjectNode();
            String examRef = extractExamIdentifier(msg);
            if (examRef != null) args.put("examIdentifier", examRef);
            ObjectNode out = toolExecutor.executeTool("ADMIN", "list_exam_questions", args, context, dataChanged, actions);
            return new ResultBundle(formatQuestionList(out), List.of(
                    "Generate 5 more questions",
                    "Adjust exam difficulty to HARD"
            ));
        }

        // 10. List exams or general help
        if (lower.contains("exam") && (lower.contains("list") || lower.contains("show") || lower.contains("all"))) {
            ObjectNode out = toolExecutor.executeTool("ADMIN", "list_exams", mapper.createObjectNode(), context, dataChanged, actions);
            return new ResultBundle(formatExamsList(out), List.of(
                    "Create a 30-minute exam titled 'Advanced CSS & Grid'",
                    "Generate 5 questions about React state management"
            ));
        }

        return new ResultBundle(
                "I'm **Kuizu AI** (Built-in Mode — no API key needed, or add a Gemini/OpenAI key in ⚙️ Settings). Try asking me:\n" +
                "- **Create Exam**: *\"Create a 30-minute exam titled 'Advanced CSS & Grid' with description 'Midterm assessment'\"*\n" +
                "- **Generate Questions**: *\"Generate 5 multiple-choice questions about React state management\"*\n" +
                "- **Bulk Import**: Paste study notes or Q&A text with *\"Bulk import:...\"*\n" +
                "- **Adjust Difficulty**: *\"Make the questions in Exam #1 harder\"*\n" +
                "- **Analytics**: *\"How did the class perform on Exam #1?\"* or *\"Which questions did students struggle with the most?\"*\n" +
                "- **Student Report**: *\"Show me the history and weak areas for student PRN 12345\"*\n" +
                "- **Update Settings**: *\"Update timer to 45 minutes\"* or *\"Set exam status to CLOSED\"*",
                List.of(
                        "List all exams",
                        "Generate 5 multiple-choice questions about React state management",
                        "Create a new 30-minute exam titled 'Advanced CSS & Grid' with description 'Midterm assessment'"
                )
        );
    }

    // ==================== Formatting Helpers ====================

    private String formatExamsList(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        JsonNode arr = out.get("exams");
        if (arr == null || arr.isEmpty()) return "There are no exams in the database yet. Ask me to create one!";
        StringBuilder sb = new StringBuilder("**Exams in Kuizu (" + arr.size() + "):**\n\n");
        for (JsonNode e : arr) {
            sb.append("- **#").append(e.get("id").asText()).append(" ").append(e.get("title").asText()).append("**")
              .append(" — `").append(e.get("status").asText()).append("` | ")
              .append(e.get("timerMinutes").asInt()).append(" mins | ")
              .append(e.get("questionCount").asInt()).append(" Qs | ")
              .append(e.get("studentCount").asInt()).append(" submissions | Link: `/exam/")
              .append(e.get("uniqueLink").asText()).append("`\n");
        }
        return sb.toString();
    }

    private String formatExamCreated(ObjectNode out, String navPath) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        String navNote = navPath != null
                ? "Opening `" + navPath + "` for you now!"
                : "Your dashboard has been updated. Want me to generate questions for it now?";
        return "✅ **Exam Created!**\n\n" +
               "- **ID**: #" + out.get("examId").asText() + "\n" +
               "- **Title**: " + out.get("title").asText() + "\n" +
               "- **Timer**: " + out.get("timerMinutes").asInt() + " minutes\n" +
               "- **Status**: `" + out.get("status").asText() + "`\n" +
               "- **Share Path**: `" + out.get("sharePath").asText() + "`\n\n" +
               navNote;
    }

    private String formatNavigation(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        return "🧭 Navigating to **" + out.path("label").asText("page") + "** (`" + out.path("navigateTo").asText() + "`).";
    }

    private boolean isNavigationIntent(String lower) {
        return lower.matches(".*\\b(open|go to|take me|navigate|switch to|visit|back to|show page)\\b.*")
                || lower.equals("dashboard")
                || lower.endsWith(" page");
    }

    private ObjectNode buildNavigationArgs(String msg, String lower) {
        ObjectNode args = mapper.createObjectNode();
        String examRef = extractExamIdentifier(msg);
        if (examRef != null) args.put("examIdentifier", examRef);

        if (lower.contains("dashboard")) {
            args.put("destination", "dashboard");
            return args;
        }
        if (lower.contains("create") && lower.contains("exam")) {
            args.put("destination", "create_exam");
            return args;
        }
        if (lower.contains("question")) {
            args.put("destination", "questions");
            return args;
        }
        if (lower.contains("result") || lower.contains("analytics") || lower.contains("score")) {
            args.put("destination", "results");
            return args;
        }
        if (lower.contains("student") || lower.contains("preview") || lower.contains("link") || lower.contains("quiz")) {
            args.put("destination", "student_preview");
            return args;
        }
        return null;
    }

    private String formatExamUpdated(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        return "✅ **Exam Settings Updated!**\n\n" +
               "- **Exam**: #" + out.get("examId").asText() + " " + out.get("title").asText() + "\n" +
               "- **Timer**: " + out.get("timerMinutes").asInt() + " minutes\n" +
               "- **Status**: `" + out.get("status").asText() + "`";
    }

    private String formatGeneratedQuestions(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        StringBuilder sb = new StringBuilder("✅ **Generated & Saved " + out.get("insertedCount").asInt()
                + " " + out.get("difficulty").asText() + " Questions** into **" + out.get("examTitle").asText() + "** (#" + out.get("examId").asText() + "):\n\n");
        int i = 1;
        for (JsonNode q : out.get("questions")) {
            sb.append(i++).append(". **").append(q.get("text").asText()).append("**\n")
              .append("   - Answer: `").append(q.get("correctAnswer").asText()).append("`\n");
        }
        return sb.toString();
    }

    private String formatBulkImport(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        StringBuilder sb = new StringBuilder("✅ **Imported " + out.get("importedCount").asInt()
                + " Question(s)** into **" + out.get("examTitle").asText() + "** (#" + out.get("examId").asText() + "):\n\n");
        int i = 1;
        for (JsonNode q : out.get("questions")) {
            sb.append(i++).append(". ").append(q.get("text").asText())
              .append(" *(Answer: `").append(q.get("correctAnswer").asText()).append("`)*\n");
        }
        return sb.toString();
    }

    private String formatDifficultyAdjusted(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        return "✅ **Difficulty Updated to `" + out.get("targetDifficulty").asText() + "`** for **"
                + out.get("updatedCount").asInt() + " question(s)** in **" + out.get("examTitle").asText() + "**.";
    }

    private String formatQuestionList(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        JsonNode qs = out.get("questions");
        if (qs == null || qs.isEmpty()) return "No questions found in **" + out.get("examTitle").asText() + "** yet.";
        StringBuilder sb = new StringBuilder("**Questions in " + out.get("examTitle").asText() + " (" + qs.size() + "):**\n\n");
        for (JsonNode q : qs) {
            sb.append(q.get("number").asInt()).append(". [").append(q.get("difficulty").asText()).append("] ")
              .append(q.get("text").asText()).append(" — *Ans:* `").append(q.get("correctAnswer").asText()).append("`\n");
        }
        return sb.toString();
    }

    private String formatPerformanceSummary(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        int subs = out.get("submissionCount").asInt();
        if (subs == 0) {
            return "📊 **" + out.get("examTitle").asText() + "**: No students have submitted this exam yet.";
        }
        StringBuilder sb = new StringBuilder("📊 **Class Performance — " + out.get("examTitle").asText() + "**\n\n");
        sb.append("- **Submissions**: ").append(subs).append("\n")
          .append("- **Average Score**: ").append(out.get("averageScore").asDouble()).append(" / ").append(out.get("totalQuestions").asInt())
          .append(" (**").append(out.get("averagePercentage").asDouble()).append("%**)\n")
          .append("- **Pass Rate (>= 40%)**: ").append(out.get("passRate").asDouble()).append("% (")
          .append(out.get("passedCount").asInt()).append("/").append(subs).append(")\n")
          .append("- **Range**: ").append(out.get("lowestPercentage").asDouble()).append("% – ").append(out.get("highestPercentage").asDouble()).append("%\n");
        return sb.toString();
    }

    private String formatWeakQuestions(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        JsonNode list = out.get("weakQuestions");
        if (list == null || list.isEmpty()) {
            return "No per-question answer breakdown is available yet for **" + out.get("examTitle").asText() + "**.";
        }
        StringBuilder sb = new StringBuilder("🔍 **Weakest Questions — " + out.get("examTitle").asText() + "**\n\n");
        for (JsonNode q : list) {
            sb.append("- **Q").append(q.get("questionNumber").asInt()).append("** (")
              .append(q.get("failureRatePercent").asDouble()).append("% wrong, ")
              .append(q.get("wrongCount").asInt()).append("/").append(q.get("attempts").asInt()).append(" missed): ")
              .append(q.get("text").asText()).append("\n")
              .append("  *Most common wrong choice:* `").append(q.get("mostCommonWrongAnswer").asText()).append("`\n");
        }
        return sb.toString();
    }

    private String formatStudentReport(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        StringBuilder sb = new StringBuilder("🎓 **Student Report: " + out.get("name").asText() + " (PRN " + out.get("prn").asText() + ")**\n\n");
        sb.append("- **Exams Taken**: ").append(out.get("examsTaken").asInt()).append("\n")
          .append("- **Overall Average**: ").append(out.get("averagePercentage").asDouble()).append("%\n\n");
        JsonNode hist = out.get("examHistory");
        if (hist != null && !hist.isEmpty()) {
            sb.append("**Exam History:**\n");
            for (JsonNode h : hist) {
                sb.append("- ").append(h.get("examTitle").asText()).append(": ")
                  .append(h.get("score").asInt()).append("/").append(h.get("totalQuestions").asInt())
                  .append(" (").append(h.get("percentage").asDouble()).append("%)\n");
            }
        }
        JsonNode weak = out.get("weakAreas");
        if (weak != null && !weak.isEmpty()) {
            sb.append("\n**Weak Areas:**\n");
            for (JsonNode w : weak) {
                sb.append("- ").append(w.get("topic").asText()).append(" (").append(w.get("missedCount").asInt()).append(" missed)\n");
            }
        }
        return sb.toString();
    }

    private String formatStudentReview(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        StringBuilder sb = new StringBuilder("📝 **Quiz Review — " + out.get("examTitle").asText() + "** ("
                + out.get("score").asInt() + "/" + out.get("totalQuestions").asInt() + ", "
                + out.get("percentage").asDouble() + "%)\n\n");
        for (JsonNode a : out.get("answers")) {
            sb.append(a.get("correct").asBoolean() ? "✅" : "❌")
              .append(" **Q").append(a.get("questionNumber").asInt()).append("**: ").append(a.get("question").asText()).append("\n")
              .append("   Your answer: `").append(a.get("yourAnswer").asText()).append("`");
            if (!a.get("correct").asBoolean()) {
                sb.append(" | Correct: `").append(a.get("correctAnswer").asText()).append("`");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private String formatExplanations(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        JsonNode exps = out.get("explanations");
        if (exps == null || exps.isEmpty()) {
            return "🎉 Great news! You had no incorrect answers on **" + out.get("examTitle").asText() + "**!";
        }
        StringBuilder sb = new StringBuilder("💡 **Answer Explanations — " + out.get("examTitle").asText() + "**\n\n");
        for (JsonNode e : exps) {
            sb.append("**Q").append(e.get("questionNumber").asInt()).append(": ").append(e.get("question").asText()).append("**\n")
              .append("- Your answer: `").append(e.get("yourAnswer").asText()).append("`\n")
              .append("- Correct answer: `").append(e.get("correctAnswer").asText()).append("`\n")
              .append("- **Why**: ").append(e.get("explanation").asText()).append("\n\n");
        }
        return sb.toString();
    }

    private String formatStudyPlan(ObjectNode out) {
        if (out.has("error")) return "⚠️ " + out.get("error").asText();
        JsonNode mods = out.get("recommendedTopics");
        if (mods == null || mods.isEmpty()) {
            return "🌟 **Personalized Study Plan for " + out.get("studentName").asText() + "**\n\n"
                    + "You scored **100%** on **" + out.get("examTitle").asText() + "**! Keep your mastery sharp by tackling harder practice scenarios or advancing to the next module.";
        }
        StringBuilder sb = new StringBuilder("📚 **Personalized Study Plan for " + out.get("studentName").asText() + "**\n")
                .append("*Based on " + out.get("examTitle").asText() + " (" + out.get("score").asInt() + "/" + out.get("totalQuestions").asInt() + " — " + out.get("percentage").asDouble() + "%)*\n\n");
        for (JsonNode m : mods) {
            sb.append("**Priority ").append(m.get("priority").asInt()).append(": ").append(m.get("topic").asText())
              .append("** (").append(m.get("missedQuestions").asInt()).append(" missed)\n");
            for (JsonNode pt : m.get("focusConcepts")) {
                sb.append("- Review ").append(pt.asText()).append("\n");
            }
            sb.append("\n");
        }
        sb.append("**Next Steps:** Re-read your hints for each missed item, write 2 short practice examples per topic, and retake a timed check.");
        return sb.toString();
    }

    // ==================== Parsing Helpers ====================

    private boolean looksLikeBulkQuestions(String msg) {
        return msg.contains("\n") && (msg.contains("?") || msg.contains(":") || msg.contains("|")) && msg.length() > 60;
    }

    private String extractExamIdentifier(String msg) {
        Matcher idMatch = Pattern.compile("(?:exam\\s*#?|#)(\\d+)", Pattern.CASE_INSENSITIVE).matcher(msg);
        if (idMatch.find()) return idMatch.group(1);

        Matcher onExam = Pattern.compile("(?:on|in|for|exam)\\s+(?:the\\s+)?['\"]?([A-Za-z0-9 &+._-]{3,50}?)['\"]?(?:\\s+exam|\\s+overall|\\s+with|\\?|$)", Pattern.CASE_INSENSITIVE).matcher(msg);
        if (onExam.find()) {
            String candidate = onExam.group(1).trim();
            if (!candidate.equalsIgnoreCase("this") && !candidate.equalsIgnoreCase("the")) {
                return candidate;
            }
        }
        return null;
    }

    private String extractTopic(String msg) {
        Matcher m = Pattern.compile("(?:about|on|for)\\s+['\"]?([^'\"\\n]+?)['\"]?(?:\\s+(?:in|into|for)\\s+exam.*|$)", Pattern.CASE_INSENSITIVE).matcher(msg);
        if (m.find()) return m.group(1).trim();
        return "Software Engineering";
    }

    private String extractQuoted(String msg, String... keywords) {
        for (String kw : keywords) {
            Matcher m = Pattern.compile(kw + "\\s+['\"]([^'\"]+)['\"]", Pattern.CASE_INSENSITIVE).matcher(msg);
            if (m.find()) return m.group(1).trim();
        }
        Matcher anyQuote = Pattern.compile("['\"]([^'\"]{2,80})['\"]").matcher(msg);
        if (anyQuote.find()) return anyQuote.group(1).trim();
        return null;
    }

    private String extractQuotedAfterKeyword(String msg, String keyword) {
        Matcher m = Pattern.compile(keyword + "\\s+['\"]([^'\"]+)['\"]", Pattern.CASE_INSENSITIVE).matcher(msg);
        if (m.find()) return m.group(1).trim();
        return null;
    }

    private int extractTimerMinutes(String msg, int fallback) {
        Matcher m = Pattern.compile("(\\d+)[-\\s]*(?:minute|minutes|min)", Pattern.CASE_INSENSITIVE).matcher(msg);
        if (m.find()) return Math.max(1, Integer.parseInt(m.group(1)));
        return fallback;
    }
}
