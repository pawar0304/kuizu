# Kuizu Frontend Design System & Architecture (`design.md`)

This document outlines the UI/UX design system, responsive HTML/CSS architecture, component specifications, and REST API integration strategy for **Kuizu**, inspired by the clean, distraction-free aesthetic of the reference design (`verif.`).

---

## 1. Visual Design System & Tokens

To achieve the calm, modern, and high-focus aesthetic shown in the reference screenshot, define the following CSS Custom Properties (`:root`).

### A. Color Palette
```css
:root {
  /* Brand & Primary Actions */
  --color-primary: #1F3228;        /* Deep forest green (Submit btn, active pagination, progress ring) */
  --color-primary-hover: #2B4236;  /* Slightly lighter green for hover states */
  
  /* Backgrounds & Surfaces */
  --bg-page-gradient: linear-gradient(135deg, #F0F6F3 0%, #D9EDE6 100%);
  --bg-outer-backdrop: linear-gradient(135deg, #4E9F7C 0%, #1E5D66 100%);
  --bg-card: #FFFFFF;              /* Main quiz & dashboard container */
  --bg-input: #FFFFFF;
  
  /* Borders & Dividers */
  --border-subtle: #E2E8F0;        /* Option buttons, unselected pagination, cards */
  --border-focus: #1F3228;         /* Selected option border */
  
  /* Typography Colors */
  --text-main: #111827;            /* Headings, question text, timer value */
  --text-secondary: #6B7280;       /* PRN, "Time remaining", "Question 1 of 10" */
  --text-inverse: #FFFFFF;         /* Text on primary buttons */
  
  /* Progress Ring */
  --ring-track: #E5E7EB;           /* Unfilled circular track */
  --ring-fill: #1F3228;            /* Active progress stroke */
  
  /* Status Colors (For Admin Analytics & Hints) */
  --status-success: #10B981;
  --status-warning: #F59E0B;
  --status-danger: #EF4444;
  --hint-bg: #F3F8F5;
}
```

### B. Typography
Use a clean geometric sans-serif font stack (**Plus Jakarta Sans** or **Inter** via Google Fonts).
- **Font Family**: `'Plus Jakarta Sans', -apple-system, BlinkMacSystemFont, sans-serif`
- **Brand Logo (`Kuizu.`)**: `28px`, Weight `800`, Letter-spacing `-0.03em`
- **Question Text**: `18px`–`20px` (Desktop) / `16px` (Mobile), Weight `700`, Line-height `1.4`
- **Meta Labels (`Question 1 of 10`, `Time remaining`)**: `12px`–`13px`, Weight `500`, Color `--text-secondary`
- **Timer Value (`14 : 44 : 00`)**: `16px`, Weight `700`, `font-variant-numeric: tabular-nums` (prevents layout jitter as seconds tick down)
- **Option Buttons**: `15px`, Weight `600`

### C. Spacing, Radii & Elevation
- **Main Card Radius**: `24px` (Desktop) / `20px` (Mobile)
- **Button & Option Radius**: `10px` (Primary buttons & pagination) / `12px` (Answer options)
- **Card Shadow**: `0 10px 40px -10px rgba(31, 50, 40, 0.08)`
- **Header Height**: `72px`

---

## 2. Responsive Layout Architecture (Mobile-First HTML/CSS)

The application uses a centered container layout floating over a soft teal/mint atmospheric backdrop.

### Breakpoints
- **Mobile**: `< 768px` (Default styles)
- **Desktop / Tablet**: `>= 768px`

### Screen-by-Screen Comparison (Student Quiz View)

| Element | Desktop (`>= 768px`) | Mobile (`< 768px`) |
| :--- | :--- | :--- |
| **Top Header** | Logo on left; Avatar + Name + PRN on right | Logo on left; Avatar only on right (Name/PRN hidden to save space) |
| **Main Quiz Card** | Max-width `900px`, Padding `40px` | Full-width (`100%`), Padding `20px` |
| **Card Top Bar** | Timer on left; `Submit` button on right | Compact Timer on left; `Submit` button on right |
| **Content Grid** | **2 Columns** (`1.6fr 0.8fr`): Question + Options on left, Progress Ring centered on right | **1 Column (Flex Column)**: Progress Ring moves to the **top** (centered), Question + Options stack below |
| **Answer Options** | **2x2 CSS Grid** (`gap: 16px`) | **1 Column Stack** (`gap: 12px`) |
| **Bottom Navigation** | `Prev` + Numbered Buttons (`1`, `2`, ..., `10`) + `Next` in one centered row | Numbered buttons hidden (or horizontally scrollable). Full-width **50/50 split** for `Prev` and `Next` buttons |

---

## 3. Core Component Specifications (HTML/CSS)

### A. Circular Progress Ring (Pure CSS `conic-gradient`)
No heavy chart libraries needed. Use CSS custom property `--progress` updated via JavaScript (`(answeredCount / totalQuestions) * 100%`).
```css
.progress-ring {
  width: 140px;
  height: 140px;
  border-radius: 50%;
  background: conic-gradient(
    var(--ring-fill) calc(var(--progress, 0) * 1%), 
    var(--ring-track) 0
  );
  display: grid;
  place-items: center;
  position: relative;
}
.progress-ring::before {
  content: "";
  position: absolute;
  inset: 12px; /* Ring thickness */
  background: var(--bg-card);
  border-radius: 50%;
}
.progress-ring-text {
  position: relative;
  font-size: 24px;
  font-weight: 800;
  color: var(--text-main);
}
```

### B. Answer Option Card
```css
.options-grid {
  display: grid;
  grid-template-columns: 1fr;
  gap: 12px;
}
@media (min-width: 768px) {
  .options-grid {
    grid-template-columns: 1fr 1fr;
    gap: 16px;
  }
}
.option-btn {
  display: flex;
  align-items: center;
  padding: 14px 18px;
  background: var(--bg-input);
  border: 1.5px solid var(--border-subtle);
  border-radius: 12px;
  cursor: pointer;
  transition: all 0.2s ease;
  text-align: left;
}
.option-btn.selected {
  border-color: var(--border-focus);
  background: #F2F7F4;
}
.option-prefix {
  font-weight: 700;
  color: var(--text-secondary);
  margin-right: 16px;
}
```

### C. Pagination Controls
```css
.pagination-bar {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 32px;
}
.page-numbers {
  display: none; /* Hidden on mobile for clean 50/50 Prev/Next */
}
@media (min-width: 768px) {
  .pagination-bar {
    justify-content: center;
    gap: 8px;
  }
  .page-numbers {
    display: flex;
    gap: 8px;
  }
}
.page-btn {
  min-width: 40px;
  height: 40px;
  border-radius: 8px;
  border: 1.5px solid var(--border-subtle);
  background: #FFFFFF;
  font-weight: 600;
  cursor: pointer;
}
.page-btn.active {
  background: var(--color-primary);
  color: var(--text-inverse);
  border-color: var(--color-primary);
}
```

---

## 4. Application Views & REST API Mapping

Since the backend is pure REST (`http://localhost:8081/api`), organize the frontend into **5 distinct HTML pages** (or SPA views) sharing the same `styles.css`.

### View 1: Student Registration (`index.html?link={uniqueLink}`)
- **UI**: Centered white card matching the reference aesthetic. Displays Exam Title, Description, Duration (`timer` mins), and a form for **Full Name** and **PRN**.
- **API Calls**:
  1. On load: `GET /api/exam/{uniqueLink}` -> Populate exam title, description, timer, and store `exam.questions` in `sessionStorage`.
  2. On submit: `POST /api/student/register` with `{ name, prn }` -> Store returned `student.id`, `name`, `prn` in `sessionStorage`, then redirect to `quiz.html`.

### View 2: Student Quiz Interface (`quiz.html`)
- **UI**: Direct 1:1 implementation of the reference screenshot (`verif.` style).
  - **Header**: `Kuizu.` logo + Student avatar (initials or DiceBear avatar) + Name + PRN.
  - **Top Bar**: Countdown timer (`HH : MM : SS`) derived from `exam.timer` + Primary `Submit` button.
  - **Body**: Question counter (`Question X of N`), question text, optional **Hint** toggle button (renders `question.hint` if present), 2x2 options grid (A, B, C, D), and circular progress ring showing `answered / total`.
  - **Footer**: `Prev`, Question Number pills, `Next`.
- **State**: Keep an `answers` dictionary in memory (`{ [questionId]: selectedOptionString }`).
- **API Call**: On `Submit` click (or when timer hits `00:00:00`):
  - `POST /api/exam/submit` with `{ examId, studentId, answers }`.
  - Store result object in `sessionStorage` and redirect to `result.html`.

### View 3: Immediate Result Page (`result.html`)
- **UI**: Clean centered card reusing the `.progress-ring` to display the final **percentage** (e.g., `85%`) and **score** (`9/10`).
- **Data**: Read directly from the `POST /api/exam/submit` response stored in `sessionStorage`.

### View 4: Admin Authentication (`admin-login.html`)
- **UI**: Minimalist card with a toggle between **Login** and **Create Account**.
- **API Calls**:
  - `POST /api/admin/login` -> On `200 OK`, save admin session info and navigate to `admin-dashboard.html`.
  - `POST /api/admin/signup` -> Create new admin account.

### View 5: Admin Dashboard (`admin-dashboard.html`)
- **UI**: Same soft mint background and crisp white cards.
  - **Top Bar**: `Kuizu. Admin` logo + `+ Create Exam` primary button + `Logout`.
  - **Exams Grid**: Cards displaying each exam (`title`, `timer`, `uniqueLink` with a **Copy Link** button, `+ Add Questions`, and `View Results`).
  - **Modals / Drawers**:
    1. **Create Exam Modal**: Form for `title`, `description`, `timer`, `uniqueLink` -> `POST /api/exam/create`.
    2. **Add Question Modal**: Form for `text`, `type` (`MULTIPLE_CHOICE` / `TRUE_FALSE`), `option1`–`option4`, `correctAnswer`, `hint` -> `POST /api/question/add`.
    3. **Results Analytics Modal/View**: Clean responsive table showing Student Name, PRN, Score, and Percentage fetched from `GET /api/results/{examId}`.
- **API Call on Load**: `GET /api/exam/all`.

---

## 5. Recommended File Structure

```text
kuizu-frontend/
├── css/
│   ├── styles.css          # Design tokens, base reset, buttons, cards, header
│   ├── quiz.css            # Progress ring, 2x2 options grid, pagination
│   └── admin.css           # Dashboard grid, modals, responsive tables
├── js/
│   ├── api.js              # Base URL config (http://localhost:8081/api) & fetch wrapper
│   ├── student.js          # Registration, timer logic, quiz state, submission
│   └── admin.js            # Auth, exam CRUD, question builder, results table
├── index.html              # Student Entry & Registration
├── quiz.html               # Main Quiz Screen (Reference Design)
├── result.html             # Student Score Summary
├── admin-login.html        # Admin Login / Signup
└── admin-dashboard.html    # Admin Exam & Analytics Dashboard
```