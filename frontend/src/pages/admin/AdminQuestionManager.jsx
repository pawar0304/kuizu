import { useState, useEffect } from 'react';
import { useParams, useNavigate, useLocation } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react';
import InputField from '../../components/InputField';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './AdminQuestionManager.css';

const AdminQuestionManager = () => {
  const { examId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const [examDetails, setExamDetails] = useState(location.state?.exam || null);

  const [questions, setQuestions] = useState([]);
  const [text, setText] = useState('');
  const [option1, setOption1] = useState('');
  const [option2, setOption2] = useState('');
  const [option3, setOption3] = useState('');
  const [option4, setOption4] = useState('');
  const [correctAnswer, setCorrectAnswer] = useState('');
  const [hint, setHint] = useState('');
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [showShare, setShowShare] = useState(false);

  useEffect(() => {
    if (!localStorage.getItem('adminAuth')) {
      navigate('/admin/login');
      return;
    }
    let active = true;
    const load = async () => {
      try {
        const [qResp, eResp] = await Promise.all([
          fetch(`${API_BASE_URL}/question/exam/${examId}`),
          fetch(`${API_BASE_URL}/exam/id/${examId}`)
        ]);
        if (qResp.ok && active) {
          setQuestions(await qResp.json());
        }
        if (eResp.ok && active) {
          setExamDetails(await eResp.json());
        }
      } catch (err) {
        console.error('Failed to fetch questions', err);
      }
    };
    load();
    window.addEventListener('kuizu:data-updated', load);
    return () => {
      active = false;
      window.removeEventListener('kuizu:data-updated', load);
    };
  }, [navigate, examId]);

  const handleAddQuestion = async (e) => {
    e.preventDefault();
    setError('');
    setSuccessMsg('');

    const options = [option1, option2, option3, option4];
    if (!options.includes(correctAnswer)) {
      setError('Correct answer must exactly match one of the options.');
      return;
    }

    try {
      const response = await fetch(`${API_BASE_URL}/question/add`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          exam: { id: parseInt(examId, 10) },
          text,
          option1,
          option2,
          option3,
          option4,
          correctAnswer,
          hint
        })
      });

      if (response.ok) {
        const addedQuestion = await response.json();
        setQuestions((prev) => [...prev, addedQuestion]);
        setSuccessMsg('Question added successfully!');
        setText('');
        setOption1('');
        setOption2('');
        setOption3('');
        setOption4('');
        setCorrectAnswer('');
        setHint('');
      } else {
        setError('Failed to add question.');
      }
    } catch {
      setError('Connection error.');
    }
  };

  const handleDeleteQuestion = async (qId) => {
    try {
      const resp = await fetch(`${API_BASE_URL}/question/${qId}`, { method: 'DELETE' });
      if (resp.ok) {
        setQuestions((prev) => prev.filter((q) => q.id !== qId));
      }
    } catch (err) {
      console.error('Failed to delete question', err);
    }
  };

  const shareLink = examDetails ? `${window.location.origin}/exam/${examDetails.uniqueLink}` : '';

  if (showShare) {
    return (
      <div className="question-manager-container">
        <header className="dashboard-header">
          <div className="header-content">
            <h1>Exam Ready to Share!</h1>
            <Button variant="secondary" onClick={() => navigate('/admin/dashboard')}>
              Back to Dashboard
            </Button>
          </div>
        </header>
        <main className="grid-container">
          <div className="col-12 success-card" style={{ maxWidth: '600px', margin: '0 auto' }}>
            <h2 style={{ textAlign: 'center', color: 'var(--accent)' }}>Your Exam is Live</h2>
            <div className="share-section" style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '24px', margin: '32px 0', padding: '24px', backgroundColor: 'var(--background)', borderRadius: '12px' }}>
              <div className="link-box" style={{ textAlign: 'center', wordBreak: 'break-all' }}>
                <p><strong>Share Link:</strong></p>
                <a href={shareLink} target="_blank" rel="noopener noreferrer" style={{ color: 'var(--primary)', fontWeight: 'bold' }}>{shareLink}</a>
              </div>
              <div className="qr-box" style={{ textAlign: 'center' }}>
                <p><strong>QR Code:</strong></p>
                <QRCodeSVG value={shareLink} size={150} />
              </div>
            </div>
            <div className="next-actions" style={{ display: 'flex', justifyContent: 'center' }}>
              <Button variant="primary" onClick={() => navigate('/admin/dashboard')}>
                Done
              </Button>
            </div>
          </div>
        </main>
      </div>
    );
  }

  return (
    <div className="question-manager-container">
      <header className="dashboard-header">
        <div className="header-content">
          <div>
            <h1>{examDetails ? `${examDetails.title} — Questions` : 'Add Questions to Exam'}</h1>
            {examDetails && (
              <small style={{ color: 'var(--text-light)' }}>
                Exam #{examDetails.id} • {examDetails.timer} mins • Status: {examDetails.status || 'ACTIVE'}
              </small>
            )}
          </div>
          <div style={{ display: 'flex', gap: '10px' }}>
            <Button variant="secondary" onClick={() => navigate('/admin/dashboard')}>
              Dashboard
            </Button>
            <Button variant="action" onClick={() => setShowShare(true)}>
              Share & QR Link
            </Button>
          </div>
        </div>
      </header>

      <main className="grid-container question-main">
        <div className="col-8">
          <div className="manager-card">
            <h2>Add New Question</h2>
            <form onSubmit={handleAddQuestion} className="question-form">
              <InputField
                label="Question Text"
                value={text}
                onChange={(e) => setText(e.target.value)}
                required
              />
              <div className="options-grid">
                <InputField label="Option 1" value={option1} onChange={(e) => setOption1(e.target.value)} required />
                <InputField label="Option 2" value={option2} onChange={(e) => setOption2(e.target.value)} required />
                <InputField label="Option 3" value={option3} onChange={(e) => setOption3(e.target.value)} required />
                <InputField label="Option 4" value={option4} onChange={(e) => setOption4(e.target.value)} required />
              </div>
              <InputField
                label="Correct Answer (Exact text)"
                value={correctAnswer}
                onChange={(e) => setCorrectAnswer(e.target.value)}
                required
              />
              <InputField
                label="Hint (Optional)"
                value={hint}
                onChange={(e) => setHint(e.target.value)}
              />

              {error && <div className="error-text">{error}</div>}
              {successMsg && <div className="success-text">{successMsg}</div>}

              <Button type="submit" variant="action">Add Question</Button>
            </form>
          </div>
        </div>

        <div className="col-4">
          <div className="manager-card summary-card">
            <h2>Exam Questions ({questions.length})</h2>
            {questions.length === 0 ? (
              <p className="no-questions">No questions added yet. Add manually or ask Kuizu AI to generate/import questions!</p>
            ) : (
              <ul className="questions-list">
                {questions.map((q, idx) => (
                  <li key={q.id || idx} className="question-item">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px' }}>
                      <div>
                        <strong>Q{idx + 1}:</strong> {q.text}
                        <div className="question-meta">
                          <span className="diff-badge">{q.difficulty || 'MEDIUM'}</span>
                          <span className="ans-preview">Ans: {q.correctAnswer}</span>
                        </div>
                      </div>
                      {q.id && (
                        <button
                          type="button"
                          className="q-delete-btn"
                          onClick={() => handleDeleteQuestion(q.id)}
                          title="Delete question"
                        >
                          ✕
                        </button>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      </main>
    </div>
  );
};

export default AdminQuestionManager;
