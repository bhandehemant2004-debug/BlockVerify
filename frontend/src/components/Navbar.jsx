import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export default function Navbar() {
  const { auth, logout } = useAuth();
  const navigate = useNavigate();

  const portalPath =
    auth?.role === 'ADMIN'
      ? '/admin'
      : auth?.role === 'INSTITUTE'
      ? '/institute'
      : auth?.role === 'STUDENT'
      ? '/student'
      : null;

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <nav className="navbar">
      <Link to="/verify" className="navbar-brand">
        <span>BlockVerify</span>
      </Link>

      <div className="navbar-links">
        <NavLink to="/verify" className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}>
          Verify Credential
        </NavLink>

        {portalPath && (
          <NavLink to={portalPath} className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}>
            {auth.role === 'ADMIN'
              ? 'Admin Dashboard'
              : auth.role === 'INSTITUTE'
              ? 'Institute Dashboard'
              : 'Student Portal'}
          </NavLink>
        )}

        {!auth ? (
          <>
            <NavLink to="/login" className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}>
              Login
            </NavLink>
            <NavLink to="/register" className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}>
              Student Register
            </NavLink>
          </>
        ) : (
          <>
            <span className="nav-user">
              {auth.fullName} ({auth.role})
            </span>
            <button type="button" className="btn btn-outline btn-sm" onClick={handleLogout}>
              Sign Out
            </button>
          </>
        )}
      </div>
    </nav>
  );
}
