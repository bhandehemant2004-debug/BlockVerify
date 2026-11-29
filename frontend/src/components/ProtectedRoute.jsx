import { Navigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export function homePathForRole(role) {
  if (role === 'ADMIN') return '/admin';
  if (role === 'INSTITUTE') return '/institute';
  if (role === 'STUDENT') return '/student';
  return '/verify';
}

export default function ProtectedRoute({ allowedRole, children }) {
  const { auth } = useAuth();
  if (!auth?.token) {
    return <Navigate to="/login" replace />;
  }
  if (allowedRole && auth.role !== allowedRole) {
    return <Navigate to={homePathForRole(auth.role)} replace />;
  }
  return children;
}
