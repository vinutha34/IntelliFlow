import axios from 'axios';

// Locally the CRA proxy forwards /api to Spring Boot on :8080.
// In production (Vercel) set REACT_APP_API_BASE_URL to the backend URL,
// e.g. https://intelliflow-backend.onrender.com/api
const api = axios.create({
  baseURL: process.env.REACT_APP_API_BASE_URL || '/api',
});

// Attach the JWT saved at login to every request.
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token');
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// If the backend says 401 (missing/expired token), clear it and go to login.
api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401
        && !window.location.pathname.startsWith('/login')
        && !window.location.pathname.startsWith('/register')) {
      localStorage.removeItem('token');
      localStorage.removeItem('user');
      window.location.href = '/login';
    }
    return Promise.reject(error);
  }
);

export function logout() {
  localStorage.removeItem('token');
  localStorage.removeItem('user');
}

export default api;
