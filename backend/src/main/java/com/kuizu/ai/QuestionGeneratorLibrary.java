package com.kuizu.ai;

import com.kuizu.entity.Exam;
import com.kuizu.entity.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * Provides rich topic-aware MCQ generation and deterministic difficulty transformation
 * when running without an external LLM API key or when invoked directly by tools.
 */
public final class QuestionGeneratorLibrary {

    private QuestionGeneratorLibrary() {}

    private record TemplateQ(String text, String o1, String o2, String o3, String o4, String correct, String hint, String topic, String explanation) {}

    public static List<Question> generateTopicQuestions(Exam exam, String topic, int count, String difficulty) {
        String lower = topic != null ? topic.toLowerCase() : "";
        List<TemplateQ> pool = new ArrayList<>();

        if (lower.contains("react")) {
            pool.addAll(reactBank());
        } else if (lower.contains("spring") || lower.contains("boot")) {
            pool.addAll(springBootBank());
        } else if (lower.contains("css") || lower.contains("grid") || lower.contains("flex")) {
            pool.addAll(cssGridBank());
        } else if (lower.contains("sql") || lower.contains("mysql") || lower.contains("database")) {
            pool.addAll(sqlBank());
        } else if (lower.contains("java")) {
            pool.addAll(javaBank());
        } else if (lower.contains("python")) {
            pool.addAll(pythonBank());
        }

        String safeTopic = (topic == null || topic.isBlank()) ? "General Concepts" : topic.trim();
        while (pool.size() < count) {
            int idx = pool.size() + 1;
            pool.add(dynamicTemplate(safeTopic, idx));
        }

        List<Question> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            TemplateQ t = pool.get(i);
            Question q = new Question();
            q.setExam(exam);
            q.setType("MCQ");
            q.setText(t.text());
            q.setOption1(t.o1());
            q.setOption2(t.o2());
            q.setOption3(t.o3());
            q.setOption4(t.o4());
            q.setCorrectAnswer(t.correct());
            q.setHint(t.hint());
            q.setTopic(t.topic());
            q.setDifficulty(difficulty);
            q.setExplanation(t.explanation());
            if ("HARD".equals(difficulty) && i < reactBank().size() + 20) {
                adjustQuestionDifficulty(q, "HARD");
            } else if ("EASY".equals(difficulty)) {
                adjustQuestionDifficulty(q, "EASY");
            }
            result.add(q);
        }
        return result;
    }

    public static void adjustQuestionDifficulty(Question q, String targetDifficulty) {
        String cleanText = q.getText() == null ? "" : q.getText()
                .replaceFirst("^\\[Advanced Scenario\\]\\s*", "")
                .replaceFirst("^\\[Foundations\\]\\s*", "")
                .replaceFirst("\\s*\\(Choose the most accurate architectural answer\\)\\s*$", "")
                .trim();

        if ("HARD".equals(targetDifficulty)) {
            q.setText("[Advanced Scenario] " + cleanText + " (Choose the most accurate architectural answer)");
            if (q.getHint() != null && !q.getHint().isBlank()) {
                q.setHint("Consider edge cases and production trade-offs: " + q.getHint());
            } else {
                q.setHint("Eliminate options that violate best practices or introduce side effects.");
            }
        } else if ("EASY".equals(targetDifficulty)) {
            q.setText("[Foundations] " + cleanText);
            if (q.getHint() == null || q.getHint().isBlank()) {
                q.setHint("Focus on the core definition of the concept.");
            } else {
                q.setHint("Quick clue: " + q.getHint().replaceFirst("^Consider edge cases and production trade-offs:\\s*", ""));
            }
        } else {
            q.setText(cleanText);
        }
        q.setDifficulty(targetDifficulty);
    }

    private static TemplateQ dynamicTemplate(String topic, int index) {
        return switch (index % 5) {
            case 1 -> new TemplateQ(
                    "Which principle is most critical when designing solutions with " + topic + "?",
                    "Clear separation of concerns and predictable state flow",
                    "Duplicating core logic across every module",
                    "Bypassing validation to reduce latency",
                    "Hardcoding environment secrets into client bundles",
                    "Clear separation of concerns and predictable state flow",
                    "Think about maintainability and modularity in " + topic + ".",
                    topic,
                    "Separation of concerns ensures " + topic + " systems remain testable, maintainable, and resilient to change."
            );
            case 2 -> new TemplateQ(
                    "What is a common pitfall developers encounter when implementing " + topic + " in production?",
                    "Ignoring edge cases, error boundaries, and input validation",
                    "Using descriptive naming conventions",
                    "Writing automated integration tests",
                    "Documenting API contracts clearly",
                    "Ignoring edge cases, error boundaries, and input validation",
                    "Consider what causes runtime failures in real-world deployments.",
                    topic,
                    "Failing to handle edge cases and validation leads to brittle behavior in " + topic + " applications."
            );
            case 3 -> new TemplateQ(
                    "When optimizing performance in " + topic + ", which strategy should generally come first?",
                    "Measuring bottlenecks with profiling tools before targeted optimization",
                    "Rewriting the entire codebase in assembly",
                    "Removing all error handling and logging",
                    "Caching mutable user-specific data globally without invalidation",
                    "Measuring bottlenecks with profiling tools before targeted optimization",
                    "Premature optimization without metrics often wastes effort.",
                    topic,
                    "Profiling identifies actual bottlenecks in " + topic + " so optimizations target real issues."
            );
            case 4 -> new TemplateQ(
                    "Which practice best improves reliability and debugging in " + topic + "?",
                    "Structured logging, deterministic behavior, and unit test coverage",
                    "Swallowing exceptions silently in catch blocks",
                    "Relying solely on manual production checks",
                    "Disabling type and schema validation",
                    "Structured logging, deterministic behavior, and unit test coverage",
                    "Consider how teams detect and diagnose regressions quickly.",
                    topic,
                    "Deterministic tests and structured logs make regressions in " + topic + " easy to isolate and fix."
            );
            default -> new TemplateQ(
                    "In a team workflow involving " + topic + ", what ensures consistent collaboration?",
                    "Shared conventions, clear interfaces, and peer code reviews",
                    "Each developer inventing incompatible data formats",
                    "Skipping version control branches",
                    "Deploying untested changes directly to production",
                    "Shared conventions, clear interfaces, and peer code reviews",
                    "Think about how multiple engineers integrate changes safely.",
                    topic,
                    "Consistent interfaces and reviews keep " + topic + " codebases cohesive as teams scale."
            );
        };
    }

    private static List<TemplateQ> reactBank() {
        return List.of(
                new TemplateQ(
                        "Why should React state updates treat state objects and arrays as immutable?",
                        "React uses shallow reference comparison to detect changes and trigger re-renders",
                        "JavaScript forbids mutating objects inside functions",
                        "Mutating state automatically deletes the component from the DOM",
                        "Immutability compresses the bundle size at compile time",
                        "React uses shallow reference comparison to detect changes and trigger re-renders",
                        "Think about how React checks whether prevState === nextState.",
                        "React State Management",
                        "React compares object references with Object.is; mutating in place keeps the same reference so React may skip re-rendering."
                ),
                new TemplateQ(
                        "When calling setCount(count + 1) three times in a single event handler, what happens unless functional updates are used?",
                        "All three calls read the same stale snapshot of count, incrementing only by 1",
                        "React throws an InfiniteLoopError immediately",
                        "count is incremented by 3 synchronously on the first call",
                        "The component unmounts and remounts three times",
                        "All three calls read the same stale snapshot of count, incrementing only by 1",
                        "State values stay fixed within a single render's closure.",
                        "React State Management",
                        "Because state in a render is a snapshot, passing a value batches to the same target; use prev => prev + 1 to queue updates sequentially."
                ),
                new TemplateQ(
                        "When is useReducer generally preferred over useState in React?",
                        "When a component has complex state transitions or multiple sub-values that update together",
                        "Whenever you only need a single boolean toggle",
                        "To replace CSS styling inside JSX",
                        "Only when making direct SQL queries from the browser",
                        "When a component has complex state transitions or multiple sub-values that update together",
                        "Think about action-based state transitions and centralized reducer logic.",
                        "React State Management",
                        "useReducer centralizes multi-field or interdependent state transitions into a pure reducer function."
                ),
                new TemplateQ(
                        "What is the primary purpose of lifting state up in React?",
                        "Sharing synchronized state between sibling components via their closest common ancestor",
                        "Moving state variables into localStorage automatically",
                        "Preventing parent components from ever re-rendering",
                        "Converting class components into static HTML",
                        "Sharing synchronized state between sibling components via their closest common ancestor",
                        "Data flows top-down in React via props.",
                        "React State Management",
                        "Moving state to the lowest common ancestor gives multiple child components a single source of truth via props."
                ),
                new TemplateQ(
                        "What is a common performance pitfall when storing rapidly changing values in React Context?",
                        "Every consumer component subscribed to that Context re-renders whenever the Context value reference changes",
                        "Context values cannot hold JavaScript objects",
                        "Context automatically clears on every browser resize",
                        "Context blocks asynchronous fetch requests",
                        "Every consumer component subscribed to that Context re-renders whenever the Context value reference changes",
                        "Consider how memoizing the provider value or splitting contexts prevents excess renders.",
                        "React State Management",
                        "All consumers re-render when the Provider's value changes by reference, so splitting contexts or memoizing values avoids unnecessary work."
                ),
                new TemplateQ(
                        "Why should derived values (like fullName from firstName + lastName) be computed during render instead of stored in separate state?",
                        "Avoiding redundant state prevents synchronization bugs and unnecessary extra render cycles",
                        "React forbids storing strings in useState",
                        "Derived values cannot be displayed inside JSX",
                        "Computing during render skips Virtual DOM diffing",
                        "Avoiding redundant state prevents synchronization bugs and unnecessary extra render cycles",
                        "Keep state minimal and derive everything else from it.",
                        "React State Management",
                        "Duplicating derivable data in state risks getting out of sync; computing it directly from existing state is simpler and bug-free."
                )
        );
    }

    private static List<TemplateQ> springBootBank() {
        return List.of(
                new TemplateQ(
                        "What does the @SpringBootApplication annotation combine?",
                        "@Configuration, @EnableAutoConfiguration, and @ComponentScan",
                        "@Entity, @Table, and @Repository",
                        "@RestController, @RequestMapping, and @Autowired",
                        "@Transactional, @Async, and @Scheduled",
                        "@Configuration, @EnableAutoConfiguration, and @ComponentScan",
                        "It is a meta-annotation on the main application class.",
                        "Spring Boot Fundamentals",
                        "@SpringBootApplication bundles configuration, auto-configuration, and component scanning into one annotation."
                ),
                new TemplateQ(
                        "Which Spring annotation maps HTTP POST requests onto a specific controller handler method?",
                        "@PostMapping",
                        "@GetMapping",
                        "@Service",
                        "@Repository",
                        "@PostMapping",
                        "Look for the HTTP-method-specific shortcut for @RequestMapping(method = RequestMethod.POST).",
                        "Spring Web MVC",
                        "@PostMapping is a composed annotation equivalent to @RequestMapping(method = RequestMethod.POST)."
                ),
                new TemplateQ(
                        "In Spring Data JPA, why is @Transactional important on service methods that perform multiple dependent writes?",
                        "It ensures all database operations commit together or roll back atomically on failure",
                        "It converts REST JSON responses into XML",
                        "It disables foreign key checks in MySQL",
                        "It exposes the method as a public HTTP endpoint",
                        "It ensures all database operations commit together or roll back atomically on failure",
                        "Think about ACID atomicity across multiple repository calls.",
                        "Spring Data JPA",
                        "@Transactional wraps the method in a database transaction so partial failures roll back cleanly."
                ),
                new TemplateQ(
                        "What is the role of @RestController compared to @Controller in Spring Boot?",
                        "@RestController combines @Controller and @ResponseBody to serialize return values directly as JSON/HTTP body",
                        "@RestController creates a MySQL table automatically",
                        "@RestController can only serve static HTML templates",
                        "@RestController disables CORS across all ports",
                        "@RestController combines @Controller and @ResponseBody to serialize return values directly as JSON/HTTP body",
                        "REST APIs return serialized payloads rather than view names.",
                        "Spring Web MVC",
                        "@RestController automatically applies @ResponseBody to every handler method."
                ),
                new TemplateQ(
                        "Why is constructor injection generally recommended over field @Autowired injection in Spring?",
                        "It enables immutable final dependencies, easier unit testing without Spring context, and clear required dependencies",
                        "Constructor injection skips Spring IoC container registration",
                        "Field injection causes syntax errors in Java 17",
                        "Constructor injection automatically encrypts database passwords",
                        "It enables immutable final dependencies, easier unit testing without Spring context, and clear required dependencies",
                        "Think about testability and final fields.",
                        "Spring Dependency Injection",
                        "Constructor injection lets classes declare final dependencies and be instantiated directly in plain unit tests."
                )
        );
    }

    private static List<TemplateQ> cssGridBank() {
        return List.of(
                new TemplateQ(
                        "What does `grid-template-columns: repeat(3, 1fr);` define in CSS Grid?",
                        "Three equal-width flexible columns sharing available container space",
                        "Three fixed 1px columns",
                        "Three rows stacked vertically with 1rem margin",
                        "A single column repeated across three pages",
                        "Three equal-width flexible columns sharing available container space",
                        "`fr` stands for fractional unit of remaining free space.",
                        "CSS Grid",
                        "`1fr` distributes available grid track space equally across the three columns."
                ),
                new TemplateQ(
                        "Which CSS Grid property controls spacing between both rows and columns in one shorthand?",
                        "gap",
                        "padding",
                        "grid-auto-flow",
                        "z-index",
                        "gap",
                        "It replaced the older `grid-gap` shorthand.",
                        "CSS Grid",
                        "The `gap` property (row-gap and column-gap) sets gutters strictly between grid tracks without adding outer margins."
                ),
                new TemplateQ(
                        "How does `repeat(auto-fit, minmax(240px, 1fr))` behave in a responsive CSS Grid?",
                        "It wraps as many >=240px columns as fit and stretches them to fill leftover space",
                        "It locks the grid to exactly 240 columns",
                        "It hides overflow items on mobile screens",
                        "It forces every item to stack in 1 column regardless of viewport width",
                        "It wraps as many >=240px columns as fit and stretches them to fill leftover space",
                        "Think about responsive card grids without media queries.",
                        "Responsive CSS Grid",
                        "`auto-fit` collapses empty tracks and `minmax(240px, 1fr)` expands filled cards to fill the row."
                ),
                new TemplateQ(
                        "Which property aligns a grid item along the inline (horizontal) axis inside its own grid cell?",
                        "justify-self",
                        "align-items",
                        "flex-direction",
                        "grid-template-areas",
                        "justify-self",
                        "`justify-*` acts on the inline/row axis; `*-self` targets a single item.",
                        "CSS Grid",
                        "`justify-self` positions an individual grid item horizontally within its grid area."
                ),
                new TemplateQ(
                        "What is the key difference between CSS Flexbox and CSS Grid?",
                        "Flexbox is primarily 1-dimensional (row OR column), whereas Grid is 2-dimensional (rows AND columns)",
                        "Grid cannot align items vertically",
                        "Flexbox only works in Internet Explorer",
                        "Grid automatically fetches remote data",
                        "Flexbox is primarily 1-dimensional (row OR column), whereas Grid is 2-dimensional (rows AND columns)",
                        "Think about 1D axis alignment vs 2D layout matrices.",
                        "CSS Layout",
                        "Flexbox excels at 1D content distribution; CSS Grid manages 2D row-and-column layouts simultaneously."
                )
        );
    }

    private static List<TemplateQ> sqlBank() {
        return List.of(
                new TemplateQ(
                        "What is the difference between INNER JOIN and LEFT JOIN in SQL?",
                        "INNER JOIN returns only matching rows, while LEFT JOIN returns all left-table rows plus matched right-table rows (or NULL)",
                        "LEFT JOIN deletes unmatched rows from the right table",
                        "INNER JOIN only works on primary keys",
                        "LEFT JOIN sorts results alphabetically automatically",
                        "INNER JOIN returns only matching rows, while LEFT JOIN returns all left-table rows plus matched right-table rows (or NULL)",
                        "Consider what happens when a left row has no matching right row.",
                        "SQL Joins",
                        "LEFT JOIN preserves every row from the left table, filling NULL for right-table columns when no match exists."
                ),
                new TemplateQ(
                        "Which SQL clause filters aggregated groups created by GROUP BY?",
                        "HAVING",
                        "WHERE",
                        "ORDER BY",
                        "DISTINCT",
                        "HAVING",
                        "WHERE filters rows before grouping; another clause filters after grouping.",
                        "SQL Aggregation",
                        "HAVING filters groups after aggregate functions like COUNT() or AVG() have been computed."
                ),
                new TemplateQ(
                        "Why do database indexes speed up SELECT queries while slightly slowing down INSERT/UPDATE operations?",
                        "Indexes maintain sorted lookup structures (e.g. B-trees) that accelerate reads but must also be updated on writes",
                        "Indexes compress table rows into ZIP files",
                        "Indexes move data from disk into browser cookies",
                        "Indexes disable transaction logging",
                        "Indexes maintain sorted lookup structures (e.g. B-trees) that accelerate reads but must also be updated on writes",
                        "Think about the read-vs-write trade-off of B-tree structures.",
                        "Database Indexing",
                        "An index lets the engine locate rows in O(log n) instead of full table scans, at the cost of maintaining the index on writes."
                ),
                new TemplateQ(
                        "What does a FOREIGN KEY constraint enforce in a relational database?",
                        "Referential integrity ensuring child values match an existing parent key (or NULL if allowed)",
                        "Automatic encryption of every string column",
                        "That every column in a table is unique",
                        "Automatic pagination of query results",
                        "Referential integrity ensuring child values match an existing parent key (or NULL if allowed)",
                        "Think about parent-child table relationships.",
                        "Relational Integrity",
                        "Foreign keys prevent orphan child records by validating references against the parent table."
                ),
                new TemplateQ(
                        "Which isolation anomaly occurs when a transaction reads uncommitted changes from another concurrent transaction that later rolls back?",
                        "Dirty read",
                        "Cartesian product",
                        "Deadlock resolution",
                        "Primary key collision",
                        "Dirty read",
                        "Think about the lowest SQL isolation anomaly.",
                        "Transactions & ACID",
                        "A dirty read occurs when uncommitted, potentially rolled-back data is read by another transaction."
                )
        );
    }

    private static List<TemplateQ> javaBank() {
        return List.of(
                new TemplateQ(
                        "Why should classes that override equals() in Java also override hashCode()?",
                        "Hash-based collections like HashMap and HashSet require equal objects to produce identical hash codes",
                        "Java refuses to compile equals() without hashCode()",
                        "hashCode() automatically serializes objects to JSON",
                        "equals() is only called by the garbage collector",
                        "Hash-based collections like HashMap and HashSet require equal objects to produce identical hash codes",
                        "Think about the equals/hashCode contract in HashMap buckets.",
                        "Java Collections",
                        "If two equal objects have different hash codes, HashMap may place them in different buckets and fail lookups."
                ),
                new TemplateQ(
                        "What is the key difference between ArrayList and LinkedList in Java?",
                        "ArrayList uses a dynamic contiguous array (O(1) random access), while LinkedList uses doubly-linked nodes",
                        "LinkedList cannot store null elements",
                        "ArrayList is always thread-safe without synchronization",
                        "LinkedList uses less memory per element than ArrayList",
                        "ArrayList uses a dynamic contiguous array (O(1) random access), while LinkedList uses doubly-linked nodes",
                        "Compare index lookup cost and memory layout.",
                        "Java Collections",
                        "ArrayList provides fast O(1) indexed reads and better CPU cache locality; LinkedList stores prev/next pointers per node."
                ),
                new TemplateQ(
                        "What does the `final` keyword do when applied to a Java method parameter or local variable?",
                        "It prevents reassigning the variable reference within that scope",
                        "It makes all fields inside the referenced object immutable",
                        "It forces the method to run on a background thread",
                        "It deletes the variable immediately after first read",
                        "It prevents reassigning the variable reference within that scope",
                        "Distinguish reference reassignment from object mutability.",
                        "Java Language",
                        "`final` prevents reassigning the reference itself, though mutable objects referenced by it can still be mutated."
                ),
                new TemplateQ(
                        "Which Java Stream operation is terminal (triggers stream execution) rather than intermediate?",
                        "collect()",
                        "filter()",
                        "map()",
                        "sorted()",
                        "collect()",
                        "Intermediate operations are lazy; terminal operations produce a result or side effect.",
                        "Java Streams",
                        "filter(), map(), and sorted() are lazy intermediate operations; collect() triggers the pipeline."
                ),
                new TemplateQ(
                        "What is the primary benefit of Java's Optional<T> return type?",
                        "Explicitly signaling that a value may be absent and encouraging safe null-handling",
                        "Replacing all arrays in Java",
                        "Speeding up arithmetic operations",
                        "Bypassing checked exceptions",
                        "Explicitly signaling that a value may be absent and encouraging safe null-handling",
                        "Think about preventing unexpected NullPointerExceptions.",
                        "Java 8+ APIs",
                        "Optional makes absence explicit in method signatures and provides fluent handling via orElse/map."
                )
        );
    }

    private static List<TemplateQ> pythonBank() {
        return List.of(
                new TemplateQ(
                        "What is the key difference between a Python list and a tuple?",
                        "Lists are mutable whereas tuples are immutable after creation",
                        "Tuples can only hold integers",
                        "Lists cannot be indexed by position",
                        "Tuples automatically sort their elements",
                        "Lists are mutable whereas tuples are immutable after creation",
                        "Think about mutability and dictionary key eligibility.",
                        "Python Data Types",
                        "Tuples cannot be modified in place, making them hashable (when elements are hashable) and safe for fixed records."
                ),
                new TemplateQ(
                        "What does a Python list comprehension `[x * 2 for x in nums if x > 0]` do?",
                        "Creates a new list containing doubled values of positive items in nums",
                        "Modifies nums in place without returning anything",
                        "Creates a dictionary keyed by x",
                        "Raises a SyntaxError if nums is empty",
                        "Creates a new list containing doubled values of positive items in nums",
                        "Read the loop and filter condition inside the brackets.",
                        "Python Comprehensions",
                        "List comprehensions concisely map and filter iterables into a new list."
                ),
                new TemplateQ(
                        "Why is `def add_item(item, items=[]):` considered a Python anti-pattern?",
                        "Default mutable arguments are evaluated once at function definition and shared across calls",
                        "Python does not allow lists as parameters",
                        "Default arguments are deleted after the first call",
                        "It forces recursion on every call",
                        "Default mutable arguments are evaluated once at function definition and shared across calls",
                        "Use `items=None` and initialize inside the function body.",
                        "Python Functions",
                        "Because default objects are bound once when `def` runs, mutating `items` persists across subsequent calls."
                ),
                new TemplateQ(
                        "What is the purpose of a `with` statement (context manager) when opening files in Python?",
                        "It guarantees the file resource is closed cleanly even if an exception occurs",
                        "It loads the entire hard drive into RAM",
                        "It converts binary files into JSON automatically",
                        "It runs file I/O in parallel processes",
                        "It guarantees the file resource is closed cleanly even if an exception occurs",
                        "Think about __enter__ and __exit__ cleanup.",
                        "Python Context Managers",
                        "Context managers ensure deterministic resource cleanup via __exit__."
                ),
                new TemplateQ(
                        "What average-case time complexity does a Python dictionary (`dict`) provide for key lookup?",
                        "O(1)",
                        "O(n log n)",
                        "O(n^2)",
                        "O(log n)",
                        "O(1)",
                        "Python dicts are implemented as hash tables.",
                        "Python Data Structures",
                        "Hash table indexing provides O(1) average-case lookup, insertion, and deletion."
                )
        );
    }
}
