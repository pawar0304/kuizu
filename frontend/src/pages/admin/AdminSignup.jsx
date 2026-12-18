import { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import InputField from '../../components/InputField';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './AdminLogin.css'; // Reusing the same CSS as login for consistency

const AdminSignup = () => {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const handleSignup = async (e) => {
    e.preventDefault();
    setError('');
    
    if (password !== confirmPassword) {
      setError('Passwords do not match');
      return;
    }

    try {
      const response = await fetch(`${API_BASE_URL}/admin/signup`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ username, password }),
      });

      if (response.ok) {
        // Automatically log them in after signup
        localStorage.setItem('adminAuth', 'true');
        navigate('/admin/dashboard');
      } else {
        const errorText = await response.text();
        setError(errorText || 'Failed to create account');
      }
    } catch {
      setError('Failed to connect to the server');
    }
  };

  return (
    <div className="login-container">
      <div className="login-card">
        <h2 className="login-title">Admin Signup</h2>
        <p className="login-subtitle">Create a new Kuizu admin account</p>
        
        <form onSubmit={handleSignup} className="login-form">
          <InputField
            label="Username"
            id="username"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            placeholder="Choose a username"
            required
          />
          
          <InputField
            label="Password"
            id="password"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="Create password"
            required
          />

          <InputField
            label="Confirm Password"
            id="confirmPassword"
            type="password"
            value={confirmPassword}
            onChange={(e) => setConfirmPassword(e.target.value)}
            placeholder="Confirm password"
            required
          />
          
          {error && <div className="error-message">{error}</div>}
          
          <Button type="submit" variant="primary" className="login-submit-btn">
            Sign Up
          </Button>

          <div style={{ textAlign: 'center', marginTop: '16px', fontSize: '14px' }}>
            Already have an account? <Link to="/admin/login" style={{ color: 'var(--primary)', fontWeight: 'bold' }}>Log in</Link>
          </div>
        </form>
      </div>
    </div>
  );
};

export default AdminSignup;
