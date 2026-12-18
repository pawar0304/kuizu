
build an AI chatbot widget directly inside your Kuizu web application (React frontend + Spring Boot backend).

While the __Model Context Protocol (MCP)__ is primarily designed for external developer tools (like Claude Desktop or Cline), an __in-app chatbot__ can achieve the exact same capabilities within your web app by using LLM APIs (such as OpenAI, Anthropic, or Spring AI) combined with __Function Calling / Tool Use__.

Here is a list of everything an in-app AI assistant/chatbot would be able to do in your Kuizu project:

### 1. Quiz & Question Management

- __Generate Questions on the Fly__: You can type *"Generate 5 multiple-choice questions about React state management,"* and the chatbot will instantly generate them with options and correct answers and insert them into the database.
- __Bulk Import & Formatting__: Paste raw text or study notes into the chat, and the chatbot will automatically parse them into structured quiz questions.
- __Difficulty Adjustment__: Ask the chatbot to review an exam and make the questions harder or easier.

### 2. Student Analytics & Grading

- __Performance Summary__: Ask *"How did the class perform on the Java Spring Boot exam overall?"*, and the chatbot will query the database, calculate averages, and summarize results.
- __Identify Weak Topics__: Ask *"Which questions did students struggle with the most in Exam #2?"* to get a breakdown of failure rates per question.
- __Individual Student Reports__: Teachers can ask *"Show me the history and weak areas for student PRN 12345."*

### 3. Exam Configuration & Management

- __Create Exams via Chat__: Type *"Create a new 30-minute exam titled 'Advanced CSS & Grid' with description 'Midterm assessment',"* and the chatbot will create the exam record in the database.
- __Update Timers & Settings__: Modify exam durations or statuses simply by asking the chatbot.

### 4. Student Support & Study Assistance (For Test-Takers)

- __Explain Incorrect Answers__: After submitting a quiz, students can ask the chatbot why a specific answer was incorrect and receive a detailed educational explanation.
- __Personalized Study Plans__: Based on a student's quiz results, the chatbot can generate a tailored study plan recommending topics to review.
