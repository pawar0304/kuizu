import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import Button from '../../components/Button';
import QuizCard from '../../components/QuizCard';
import { API_BASE_URL } from '../../api/config';
import './AdminDashboard.css';

const AdminDashboard = () => {
  const navigate = useNavigate();
  const [exams, setExams] = useState([]);
  const [copiedId, setCopiedId] = useState(null);

  useEffect(() => {
    if (!localStorage.getItem('adminAuth')) {
      navigate('/admin/login');
      return;
    }

    let active = true;
    const load = async () => {
      try {
        const response = await fetch(`${API_BASE_URL}/exam/all`);
        if (response.ok && active) {
          const data = await response.json();
          setExams(data);
        }
      } catch (err) {
        console.error('Failed to fetch exams', err);
      }
    };

    load();
    window.addEventListener('kuizu:data-updated', load);
    return () => {
      active = false;
      window.removeEventListener('kuizu:data-updated', load);
    };
  }, [navigate]);

  const handleCopyLink = (e, exam) => {
    e.stopPropagation();
    const url = `${window.location.origin}/exam/${exam.uniqueLink}`;
    navigator.clipboard?.writeText(url);
    setCopiedId(exam.id);
    setTimeout(() => setCopiedId(null), 1800);
  };

  const handleLogout = () => {
    localStorage.removeItem('adminAuth');
    navigate('/admin/login');
  };

  return (
    <div className="dashboard-container">
      <header className="dashboard-header">
        <div className="header-content">
          <h1>Admin Dashboard</h1>
          <div style={{ display: 'flex', gap: '12px', alignItems: 'center' }}>
            <Button
              variant="action"
              onClick={() => navigate('/admin/exam/create')}
            >
              + Create New Exam
            </Button>
            <Button variant="secondary" onClick={handleLogout}>
              Logout
            </Button>
          </div>
        </div>
      </header>

      <main className="dashboard-main grid-container">
        <div className="col-12 section-header">
          <h2>Your Exams</h2>
        </div>

        {exams.length > 0 ? (
          exams.map((exam) => (
            <div key={exam.id} className="col-4">
              <QuizCard
                title={exam.title}
                badge={exam.status || 'ACTIVE'}
                description={`Timer: ${exam.timer} mins • Questions: ${exam.questionCount ?? 0} • Submissions: ${exam.studentCount}`}
                onClick={() => navigate(`/admin/exam/${exam.id}/questions`, { state: { exam } })}
              >
                <div className="quiz-actions" style={{ flexWrap: 'wrap' }}>
                  <Button
                    variant="primary"
                    onClick={(e) => {
                      e.stopPropagation();
                      navigate(`/admin/exam/${exam.id}/questions`, { state: { exam } });
                    }}
                  >
                    Questions
                  </Button>
                  <Button
                    variant="secondary"
                    onClick={(e) => {
                      e.stopPropagation();
                      navigate(`/admin/results/${exam.id}`);
                    }}
                  >
                    Results
                  </Button>
                  <Button
                    variant="secondary"
                    onClick={(e) => handleCopyLink(e, exam)}
                  >
                    {copiedId === exam.id ? 'Copied!' : 'Copy Link'}
                  </Button>
                </div>
              </QuizCard>
            </div>
          ))
        ) : (
          <div className="col-12 empty-state">
            <div className="empty-state-content">
              <h3>No Exams Yet</h3>
              <p>Create your first exam or ask Kuizu AI Assistant to create one!</p>
              <Button
                variant="primary"
                onClick={() => navigate('/admin/exam/create')}
                style={{ marginTop: '16px' }}
              >
                Create Exam
              </Button>
            </div>
          </div>
        )}
      </main>
    </div>
  );
};

export default AdminDashboard;
