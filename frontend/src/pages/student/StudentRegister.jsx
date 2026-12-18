import { useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import InputField from '../../components/InputField';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './StudentRegister.css';

const StudentRegister = () => {
  const { uniqueLink } = useParams();
  const navigate = useNavigate();
  const [name, setName] = useState('');
  const [prn, setPrn] = useState('');
  const [error, setError] = useState('');

  const handleRegister = async (e) => {
    e.preventDefault();
    setError('');

    try {
      const response = await fetch(`${API_BASE_URL}/student/register`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ name, prn })
      });

      if (response.ok) {
        const student = await response.json();
        // Save student ID to local storage so we know who is taking the exam
        localStorage.setItem('studentId', student.id);
        navigate(`/exam/${uniqueLink}/attempt`);
      } else {
        setError('Registration failed.');
      }
    } catch {
      setError('Connection error.');
    }
  };

  return (
    <div className="student-register-container">
      <div className="register-card">
        <h2 className="register-title">Welcome to Kuizu</h2>
        <p className="register-subtitle">Please enter your details to begin</p>
        
        <form onSubmit={handleRegister} className="register-form">
          <InputField
            label="Full Name"
            value={name}
            onChange={(e) => setName(e.target.value)}
            placeholder="John Doe"
            required
          />
          <InputField
            label="PRN Number"
            value={prn}
            onChange={(e) => setPrn(e.target.value)}
            placeholder="e.g. 12345678"
            required
          />
          
          {error && <div className="error-message">{error}</div>}
          
          <Button type="submit" variant="action" className="register-submit-btn">
            Start Exam
          </Button>
        </form>
      </div>
    </div>
  );
};

export default StudentRegister;
