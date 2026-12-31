import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import api from '../api';

export default function Login({ register }) {
  const [form, setForm] = useState({ name: '', email: '', password: '' });
  const [msg, setMsg] = useState('');
  const navigate = useNavigate();

  const submit = async (e) => {
    e.preventDefault();
    try {
      const r = await api.post(register ? '/auth/register' : '/auth/login', form);
      // Save the JWT; api.js sends it as "Authorization: Bearer <token>".
      localStorage.setItem('token', r.data.token);
      localStorage.setItem('user', JSON.stringify(r.data.user));
      setMsg('Welcome, ' + r.data.user.name);
      navigate('/');
    } catch (err) {
      setMsg(err.response?.data?.error || 'Failed. Is the backend running?');
    }
  };

  return (
    <>
      <h1>{register ? 'Register' : 'Login'}</h1>
      <form className="panel form" onSubmit={submit}>
        {register && (
          <input placeholder="Name" value={form.name}
            onChange={(e) => setForm({ ...form, name: e.target.value })} required />
        )}
        <input placeholder="Email" type="email" value={form.email}
          onChange={(e) => setForm({ ...form, email: e.target.value })} required />
        <input placeholder="Password" type="password" value={form.password}
          onChange={(e) => setForm({ ...form, password: e.target.value })} required />
        <button>{register ? 'Register' : 'Login'}</button>
        {msg && <p>{msg}</p>}
        <p>{register
          ? <Link to="/login">Already registered? Login</Link>
          : <Link to="/register">New here? Register</Link>}</p>
      </form>
    </>
  );
}
