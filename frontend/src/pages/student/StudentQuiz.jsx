import { useState, useEffect, useRef, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './StudentQuiz.css';

const StudentQuiz = () => {
  const { uniqueLink } = useParams();
  const navigate = useNavigate();

  const [examData, setExamData] = useState(null);
  const [answers, setAnswers] = useState({});
  const [timeLeft, setTimeLeft] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const timerRef = useRef(null);
  const answersRef = useRef({});
  const examDataRef = useRef(null);
  const submittedRef = useRef(false);

  useEffect(() => {
    answersRef.current = answers;
  }, [answers]);

  useEffect(() => {
    examDataRef.current = examData;
  }, [examData]);

  useEffect(() => {
    const studentId = localStorage.getItem('studentId');
    if (!studentId) {
      navigate(`/exam/${uniqueLink}`);
      return;
    }

    const fetchExam = async () => {
      try {
        const response = await fetch(`${API_BASE_URL}/exam/${uniqueLink}`);
        if (response.ok) {
          const data = await response.json();
          setExamData(data);
          setTimeLeft((data.exam.timer || 30) * 60);
        } else {
          const errBody = await response.json().catch(() => null);
          setError(errBody?.error || 'Exam not found.');
        }
      } catch {
        setError('Failed to load exam.');
      } finally {
        setLoading(false);
      }
    };

    fetchExam();
  }, [uniqueLink, navigate]);

  const handleSubmit = useCallback(async () => {
    if (submittedRef.current || !examDataRef.current) return;
    submittedRef.current = true;
    clearInterval(timerRef.current);
    const studentId = localStorage.getItem('studentId');

    try {
      const response = await fetch(`${API_BASE_URL}/exam/submit`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          studentId: parseInt(studentId, 10),
          examId: examDataRef.current.exam.id,
          answers: answersRef.current
        })
      });

      if (response.ok) {
        const result = await response.json();
        const payload = { result, totalQuestions: examDataRef.current.questions.length };
        sessionStorage.setItem('kuizu_last_result', JSON.stringify(payload));
        navigate('/exam/result', { state: payload });
      } else {
        submittedRef.current = false;
        alert('Failed to submit exam');
      }
    } catch {
      submittedRef.current = false;
      alert('Error submitting exam');
    }
  }, [navigate]);

  useEffect(() => {
    if (timeLeft > 0 && !error) {
      timerRef.current = setInterval(() => {
        setTimeLeft((prev) => {
          if (prev <= 1) {
            clearInterval(timerRef.current);
            handleSubmit();
            return 0;
          }
          return prev - 1;
        });
      }, 1000);
    }
    return () => clearInterval(timerRef.current);
  }, [timeLeft, error, handleSubmit]);

  const handleOptionSelect = (questionId, option) => {
    setAnswers({
      ...answers,
      [questionId]: option
    });
  };

  const formatTime = (seconds) => {
    const m = Math.floor(seconds / 60).toString().padStart(2, '0');
    const s = (seconds % 60).toString().padStart(2, '0');
    return `${m}:${s}`;
  };

  if (loading) return <div className="quiz-loading">Loading Exam...</div>;
  if (error) return <div className="quiz-error">{error}</div>;

  return (
    <div className="student-quiz-container">
      <header className="quiz-header">
        <div className="quiz-header-content">
          <h1>{examData.exam.title}</h1>
          <div className={`timer ${timeLeft < 60 ? 'timer-warning' : ''}`}>
            Time Left: {formatTime(timeLeft)}
          </div>
        </div>
      </header>

      <main className="quiz-main">
        {examData.questions.length === 0 ? (
          <p>No questions in this exam.</p>
        ) : (
          <div className="questions-container">
            {examData.questions.map((q, index) => (
              <div key={q.id} className="question-card">
                <h3 className="question-text">
                  <span>{index + 1}.</span> {q.text}
                </h3>
                <div className="options-list">
                  {[q.option1, q.option2, q.option3, q.option4].map((opt, i) => (
                    <label 
                      key={i} 
                      className={`option-label ${answers[q.id] === opt ? 'selected' : ''}`}
                    >
                      <input
                        type="radio"
                        name={`question-${q.id}`}
                        value={opt}
                        checked={answers[q.id] === opt}
                        onChange={() => handleOptionSelect(q.id, opt)}
                        className="option-input"
                      />
                      {opt}
                    </label>
                  ))}
                </div>
              </div>
            ))}
          </div>
        )}
        
        <div className="submit-container">
          <Button variant="action" onClick={handleSubmit}>
            Submit Exam
          </Button>
        </div>
      </main>
    </div>
  );
};

export default StudentQuiz;
