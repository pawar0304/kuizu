import { useEffect, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { PieChart, Pie, Cell, Tooltip, Legend, ResponsiveContainer } from 'recharts';
import Button from '../../components/Button';
import { API_BASE_URL, askKuizuAi } from '../../api/config';
import './StudentResult.css';

const StudentResult = () => {
  const location = useLocation();
  const navigate = useNavigate();

  const statePayload = location.state || (() => {
    try {
      const saved = sessionStorage.getItem('kuizu_last_result');
      return saved ? JSON.parse(saved) : null;
    } catch {
      return null;
    }
  })();

  const { result, totalQuestions } = statePayload || {};
  const [answerReview, setAnswerReview] = useState([]);

  useEffect(() => {
    if (!result?.id) return;
    fetch(`${API_BASE_URL}/results/detail/${result.id}`)
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (data?.answers) setAnswerReview(data.answers);
      })
      .catch(() => {});
  }, [result?.id]);

  if (!result) {
    return (
      <div className="result-container error-state">
        <h2>Result Not Found</h2>
        <p>Please take an exam first.</p>
        <Button variant="primary" onClick={() => navigate('/')}>Go Home</Button>
      </div>
    );
  }

  const total = totalQuestions || answerReview.length || result.score;
  const incorrect = Math.max(0, total - result.score);
  const data = [
    { name: 'Correct Answers', value: result.score, color: '#10b981' },
    { name: 'Incorrect Answers', value: incorrect, color: '#ef4444' }
  ];

  return (
    <div className="result-container">
      <div className="result-card result-card-wide">
        <h1>Exam Completed!</h1>
        <p className="student-info">Well done, {result.student.name} ({result.student.prn})</p>

        <div className="score-summary">
          <div className="score-box">
            <span className="score-label">Your Score</span>
            <span className="score-value">{result.score} / {total}</span>
          </div>
          <div className="score-box">
            <span className="score-label">Percentage</span>
            <span className={`score-value ${result.percentage >= 40 ? 'pass' : 'fail'}`}>
              {result.percentage.toFixed(2)}%
            </span>
          </div>
        </div>

        <div className="chart-container">
          <ResponsiveContainer width="100%" height={260}>
            <PieChart>
              <Pie
                data={data}
                cx="50%"
                cy="50%"
                innerRadius={55}
                outerRadius={90}
                paddingAngle={5}
                dataKey="value"
              >
                {data.map((entry, index) => (
                  <Cell key={`cell-${index}`} fill={entry.color} />
                ))}
              </Pie>
              <Tooltip />
              <Legend />
            </PieChart>
          </ResponsiveContainer>
        </div>

        <div className="ai-study-cta-bar">
          <Button
            variant="action"
            onClick={() => askKuizuAi('Generate a personalized study plan based on my quiz results')}
          >
            ✨ Get Personalized Study Plan
          </Button>
          {incorrect > 0 && (
            <Button
              variant="secondary"
              onClick={() => askKuizuAi('Explain all my incorrect answers')}
            >
              💡 Explain Wrong Answers
            </Button>
          )}
        </div>

        {answerReview.length > 0 && (
          <div className="answer-review-section">
            <h3>Question-by-Question Review</h3>
            <div className="answer-review-list">
              {answerReview.map((item) => (
                <div
                  key={item.questionId}
                  className={`answer-review-item ${item.correct ? 'correct' : 'incorrect'}`}
                >
                  <div className="review-header">
                    <span className="review-q-num">
                      {item.correct ? '✅' : '❌'} Question {item.questionNumber}
                    </span>
                    {!item.correct && (
                      <button
                        type="button"
                        className="ask-ai-why-btn"
                        onClick={() =>
                          askKuizuAi(`Why was my answer to question ${item.questionNumber} incorrect?`)
                        }
                      >
                        Ask AI Why
                      </button>
                    )}
                  </div>
                  <p className="review-q-text">{item.text}</p>
                  <div className="review-answers">
                    <span>
                      Your answer:{' '}
                      <strong>{item.selectedAnswer || 'Not answered'}</strong>
                    </span>
                    {!item.correct && (
                      <span className="review-correct-ans">
                        Correct answer: <strong>{item.correctAnswer}</strong>
                      </span>
                    )}
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        <div className="action-container" style={{ marginTop: '24px' }}>
          <Button variant="primary" onClick={() => navigate('/')}>
            Exit
          </Button>
        </div>
      </div>
    </div>
  );
};

export default StudentResult;
