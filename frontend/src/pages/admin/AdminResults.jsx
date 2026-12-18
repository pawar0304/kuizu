import { useState, useEffect } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './AdminResults.css';

const AdminResults = () => {
  const { examId } = useParams();
  const navigate = useNavigate();
  const [results, setResults] = useState([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!localStorage.getItem('adminAuth')) {
      navigate('/admin/login');
      return;
    }

    let active = true;
    const load = async () => {
      try {
        const response = await fetch(`${API_BASE_URL}/results/${examId}`);
        if (response.ok && active) {
          const data = await response.json();
          setResults(data);
        }
      } catch (err) {
        console.error('Failed to fetch results', err);
      } finally {
        if (active) setLoading(false);
      }
    };

    load();
    window.addEventListener('kuizu:data-updated', load);
    return () => {
      active = false;
      window.removeEventListener('kuizu:data-updated', load);
    };
  }, [navigate, examId]);

  return (
    <div className="results-container">
      <header className="dashboard-header">
        <div className="header-content">
          <h1>Exam Results</h1>
          <Button variant="secondary" onClick={() => navigate('/admin/dashboard')}>
            Back to Dashboard
          </Button>
        </div>
      </header>

      <main className="grid-container">
        <div className="col-12">
          <div className="results-card">
            <h2>Student Performance</h2>
            {loading ? (
              <p>Loading results...</p>
            ) : results.length === 0 ? (
              <p className="no-results">No students have taken this exam yet.</p>
            ) : (
              <div className="table-responsive">
                <table className="results-table">
                  <thead>
                    <tr>
                      <th>Name</th>
                      <th>PRN</th>
                      <th>Score</th>
                      <th>Percentage</th>
                    </tr>
                  </thead>
                  <tbody>
                    {results.map((r) => (
                      <tr key={r.id}>
                        <td>{r.student.name}</td>
                        <td>{r.student.prn}</td>
                        <td>{r.score}</td>
                        <td>
                          <span className={`percentage-badge ${r.percentage >= 40 ? 'pass' : 'fail'}`}>
                            {r.percentage.toFixed(2)}%
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      </main>
    </div>
  );
};

export default AdminResults;
