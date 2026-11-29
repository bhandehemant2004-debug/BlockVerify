import { createContext, useContext, useState } from 'react';
import { getStoredAuth, setStoredAuth } from '../api';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [auth, setAuth] = useState(() => getStoredAuth());

  const login = (authResponse) => {
    const session = {
      token: authResponse.token,
      email: authResponse.email,
      fullName: authResponse.fullName,
      role: authResponse.role,
    };
    setStoredAuth(session);
    setAuth(session);
  };

  const logout = () => {
    setStoredAuth(null);
    setAuth(null);
  };

  return (
    <AuthContext.Provider value={{ auth, login, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
