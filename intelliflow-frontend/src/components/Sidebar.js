import { NavLink, useNavigate } from 'react-router-dom';
import { logout } from '../api';

const links = [
  ['/', 'Dashboard'],
  ['/pipelines', 'Data Pipelines'],
  ['/ai', 'AI Data Engineer'],
  ['/monitoring', 'Pipeline Monitoring'],
  ['/quality', 'Data Quality'],
  ['/reports', 'Reports & Analytics'],
];

export default function Sidebar() {
  const navigate = useNavigate();
  const user = JSON.parse(localStorage.getItem('user') || 'null');

  const onLogout = () => {
    logout(); // clears the saved JWT
    navigate('/login');
  };

  return (
    <aside className="sidebar">
      <h2>IntelliFlow</h2>
      {links.map(([path, label]) => (
        <NavLink key={path} to={path}
          className={({ isActive }) => (isActive ? 'active' : '')}>
          {label}
        </NavLink>
      ))}
      {user
        ? <button className="logout" onClick={onLogout}>Logout ({user.name})</button>
        : <NavLink to="/login">Login</NavLink>}
    </aside>
  );
}
