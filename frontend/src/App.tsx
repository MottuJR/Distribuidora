import type { ReactNode } from 'react';
import { Navigate, Route, BrowserRouter, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './auth/AuthContext';
import { ProtectedRoute } from './auth/ProtectedRoute';
import { NAV_ITEMS, primeraRutaPermitida } from './layout/navItems';
import { LoginPage } from './pages/LoginPage';
import { InicioPage } from './pages/InicioPage';
import { SemanaPage } from './pages/SemanaPage';
import { ListasPage } from './pages/ListasPage';
import { ProductosPage } from './pages/ProductosPage';
import { CategoriasPage } from './pages/CategoriasPage';
import { ProveedoresPage } from './pages/ProveedoresPage';
import { AuditoriaPage } from './pages/AuditoriaPage';
import { ConfiguracionPage } from './pages/ConfiguracionPage';
import { ClientesPage } from './pages/ClientesPage';
import { PedidosPage } from './pages/PedidosPage';
import { PedidoFormPage } from './pages/PedidoFormPage';
import { RemitoPage } from './pages/RemitoPage';
import { RemitosPage } from './pages/RemitosPage';
import { NotaCreditoPage } from './pages/NotaCreditoPage';
import { CobrosPage } from './pages/CobrosPage';
import { CuentasPage } from './pages/CuentasPage';
import { ComprasPage } from './pages/ComprasPage';
import { StockPage } from './pages/StockPage';
import { ReportesPage } from './pages/ReportesPage';
import { GastosPage } from './pages/GastosPage';
import { EmpleadosPage } from './pages/EmpleadosPage';
import { MiCuentaPage } from './pages/MiCuentaPage';
import { CompraPage } from './pages/CompraPage';
import { ConfirmarListaPage } from './pages/ConfirmarListaPage';
import { UsuariosPage } from './pages/UsuariosPage';

// seccion: la entrada de NAV_ITEMS de la que toma los roles (por defecto, la misma ruta).
function protegida(path: string, element: ReactNode, seccion = path) {
  const roles = NAV_ITEMS.find((item) => item.key === seccion)?.roles;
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
          <Route path="/semana" element={protegida('/semana', <SemanaPage />)} />
          <Route path="/pedidos" element={protegida('/pedidos', <PedidosPage />)} />
          <Route path="/pedidos/:id" element={protegida('/pedidos/:id', <PedidoFormPage />, '/pedidos')} />
          <Route path="/pedidos/remitos" element={protegida('/pedidos/remitos', <RemitosPage />, '/pedidos')} />
          <Route path="/pedidos/:id/remito" element={protegida('/pedidos/:id/remito', <RemitoPage />, '/pedidos')} />
          <Route path="/notas-credito/:id" element={<ProtectedRoute roles={['DUENO']}><NotaCreditoPage /></ProtectedRoute>} />
          <Route path="/cobros" element={protegida('/cobros', <CobrosPage />)} />
          <Route path="/compras" element={protegida('/compras', <ComprasPage />)} />
          <Route path="/compras/:id" element={protegida('/compras/:id', <CompraPage />, '/compras')} />
          <Route path="/gastos" element={protegida('/gastos', <GastosPage />)} />
          <Route path="/empleados" element={protegida('/empleados', <EmpleadosPage />)} />
          <Route path="/mi-cuenta" element={protegida('/mi-cuenta', <MiCuentaPage />)} />
          <Route path="/reportes" element={protegida('/reportes', <ReportesPage />)} />
          <Route path="/stock" element={protegida('/stock', <StockPage />)} />
          <Route path="/cuentas" element={protegida('/cuentas', <CuentasPage />)} />
          <Route path="/clientes" element={protegida('/clientes', <ClientesPage />)} />
          <Route path="/listas" element={protegida('/listas', <ListasPage />)} />
          <Route path="/listas/:id/confirmar" element={protegida('/listas/:id/confirmar', <ConfirmarListaPage />, '/listas')} />
          <Route path="/productos" element={protegida('/productos', <ProductosPage />)} />
          <Route path="/categorias" element={protegida('/categorias', <CategoriasPage />)} />
          <Route path="/proveedores" element={protegida('/proveedores', <ProveedoresPage />)} />
          <Route path="/configuracion" element={protegida('/configuracion', <ConfiguracionPage />)} />
          <Route path="/auditoria" element={protegida('/auditoria', <AuditoriaPage />)} />
          <Route path="/usuarios" element={protegida('/usuarios', <UsuariosPage />)} />
          <Route path="*" element={<RedirectPorDefecto />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
