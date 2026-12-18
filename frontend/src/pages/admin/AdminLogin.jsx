import { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import InputField from '../../components/InputField';
import Button from '../../components/Button';
import { API_BASE_URL } from '../../api/config';
import './AdminLogin.css';

const AdminLogin = () => {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const handleLogin = async (e) => {
    e.preventDefault();
    setError('');
    
    try {
      const response = await fetch(`${API_BASE_URL}/admin/login`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ username, password }),
      });

      if (response.ok) {
        // Simple auth state for demo
        localStorage.setItem('adminAuth', 'true');
        navigate('/admin/dashboard');
      } else {
        setError('Invalid username or password');
      }
    } catch {
      setError('Failed to connect to the server');
    }
  };

  return (
    <div className="login-container">
      <div className="login-card">
        <h2 className="login-title">Admin Login</h2>
        <p className="login-subtitle">Access the Kuizu dashboard</p>
        
        <form onSubmit={handleLogin} className="login-form">
          <InputField
            label="Username"
            id="username"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            placeholder="Enter admin username"
            required
          />
          
          <InputField
            label="Password"
            id="password"
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="Enter password"
            required
          />
          
          {error && <div className="error-message">{error}</div>}
          
          <Button type="submit" variant="primary" className="login-submit-btn">
            Sign In
          </Button>

          <div style={{ textAlign: 'center', marginTop: '16px', fontSize: '14px' }}>
            Don't have an account? <Link to="/admin/signup" style={{ color: 'var(--primary)', fontWeight: 'bold' }}>Sign up</Link>
          </div>
        </form>
      </div>
    </div>
  );
};

export default AdminLogin;
