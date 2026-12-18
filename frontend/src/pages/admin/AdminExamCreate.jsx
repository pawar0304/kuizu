import { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import InputField from '../../components/InputField';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './AdminExamCreate.css';

const AdminExamCreate = () => {
  const navigate = useNavigate();
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [timer, setTimer] = useState(30);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!localStorage.getItem('adminAuth')) {
      navigate('/admin/login');
    }
  }, [navigate]);

  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');

    try {
      const response = await fetch(`${API_BASE_URL}/exam/create`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ title, description, timer: parseInt(timer, 10) })
      });

      if (response.ok) {
        const data = await response.json();
        // Skip QR code page, immediately go to add questions
        navigate(`/admin/exam/${data.id}/questions`, { state: { exam: data } });
      } else {
        setError('Failed to create exam');
      }
    } catch {
      setError('Connection error');
    }
  };

  return (
    <div className="exam-create-container">
      <header className="dashboard-header">
        <div className="header-content">
          <h1>Create New Exam</h1>
          <Button variant="secondary" onClick={() => navigate('/admin/dashboard')}>
            Back to Dashboard
          </Button>
        </div>
      </header>

      <main className="grid-container">
        <div className="col-12 form-card">
          <h2>Exam Details</h2>
          <form onSubmit={handleCreate} className="exam-form">
            <InputField
              label="Exam Title"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g., Midterm Evaluation"
              required
            />
            <InputField
              label="Description (Optional)"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Brief instructions or summary"
            />
            <InputField
              label="Timer (in minutes)"
              type="number"
              value={timer}
              onChange={(e) => setTimer(e.target.value)}
              min="1"
              required
            />
            {error && <div className="error-text">{error}</div>}
            <Button type="submit" variant="primary">Create Exam & Continue to Questions</Button>
          </form>
        </div>
      </main>
    </div>
  );
};

export default AdminExamCreate;
