import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import AdminLogin from './pages/admin/AdminLogin';
import AdminSignup from './pages/admin/AdminSignup';
import AdminDashboard from './pages/admin/AdminDashboard';
import AdminExamCreate from './pages/admin/AdminExamCreate';
import AdminQuestionManager from './pages/admin/AdminQuestionManager';
import AdminResults from './pages/admin/AdminResults';
import StudentRegister from './pages/student/StudentRegister';
import StudentQuiz from './pages/student/StudentQuiz';
import StudentResult from './pages/student/StudentResult';
import AiChatbotWidget from './components/AiChatbotWidget';

function App() {
  return (
    <Router>
      <div className="app-container">
        <Routes>
          <Route path="/" element={<Navigate to="/admin/login" />} />
          <Route path="/admin/login" element={<AdminLogin />} />
          <Route path="/admin/signup" element={<AdminSignup />} />
          <Route path="/admin/dashboard" element={<AdminDashboard />} />
          <Route path="/admin/exam/create" element={<AdminExamCreate />} />
          <Route path="/admin/exam/:examId/questions" element={<AdminQuestionManager />} />
          <Route path="/admin/results/:examId" element={<AdminResults />} />
          <Route path="/exam/:uniqueLink" element={<StudentRegister />} />
          <Route path="/exam/:uniqueLink/attempt" element={<StudentQuiz />} />
          <Route path="/exam/result" element={<StudentResult />} />
        </Routes>
        <AiChatbotWidget />
      </div>
    </Router>
  );
}

export default App;
