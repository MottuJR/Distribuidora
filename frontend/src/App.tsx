import type { ReactNode } from 'react';
import { Navigate, Route, BrowserRouter, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext';
import { ProtectedRoute } from './auth/ProtectedRoute';
import { NAV_ITEMS, primeraRutaPermitida } from './layout/navItems';
import { LoginPage } from './pages/LoginPage';
import { InicioPage } from './pages/InicioPage';
import { AuditoriaPage } from './pages/AuditoriaPage';
import { UsuariosPage } from './pages/UsuariosPage';

function protegida(path: string, element: ReactNode) {
  const roles = NAV_ITEMS.find((item) => item.key === path)?.roles;
  return <ProtectedRoute roles={roles}>{element}</ProtectedRoute>;
}

// Destino de una ruta desconocida o de "/": la primera sección que el rol puede ver.
function RedirectPorDefecto() {
  const { isAuthenticated, hasRole } = useAuth();
  return <Navigate to={isAuthenticated ? primeraRutaPermitida(hasRole) : '/login'} replace />;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/inicio" element={protegida('/inicio', <InicioPage />)} />
          <Route path="/auditoria" element={protegida('/auditoria', <AuditoriaPage />)} />
          <Route path="/usuarios" element={protegida('/usuarios', <UsuariosPage />)} />
          <Route path="*" element={<RedirectPorDefecto />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
