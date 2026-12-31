import { Routes, Route, Navigate } from 'react-router-dom';
import Sidebar from './components/Sidebar';
import Dashboard from './pages/Dashboard';
import Pipelines from './pages/Pipelines';
import AiAssistant from './pages/AiAssistant';
import Monitoring from './pages/Monitoring';
import Quality from './pages/Quality';
import Reports from './pages/Reports';
import Login from './pages/Login';

// Protected pages need a saved JWT; without one, go to /login first.
// (The backend also enforces this - this is just good UX.)
function Protected({ children }) {
  return localStorage.getItem('token') ? children : <Navigate to="/login" replace />;
}

export default function App() {
  return (
    <div className="layout">
      <Sidebar />
      <main>
        <Routes>
          <Route path="/" element={<Protected><Dashboard /></Protected>} />
          <Route path="/pipelines" element={<Protected><Pipelines /></Protected>} />
          <Route path="/ai" element={<Protected><AiAssistant /></Protected>} />
          <Route path="/monitoring" element={<Protected><Monitoring /></Protected>} />
          <Route path="/quality" element={<Protected><Quality /></Protected>} />
          <Route path="/reports" element={<Protected><Reports /></Protected>} />
          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Login register />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  );
}
