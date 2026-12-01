export type Rol = 'DUENO' | 'DEPOSITO' | 'VENDEDOR' | 'CLIENTE';

export const ROLES: { value: Rol; label: string }[] = [
  { value: 'DUENO', label: 'Dueño' },
  { value: 'DEPOSITO', label: 'Depósito' },
  { value: 'VENDEDOR', label: 'Vendedor' },
  { value: 'CLIENTE', label: 'Cliente' },
];

export interface Usuario {
  id: number;
  nombre: string;
  email: string;
  rol: Rol;
  activo: boolean;
}

export interface LoginResponse {
  token: string;
  tokenType: string;
  expiresInMinutes: number;
  usuario: Usuario;
}

export interface ApiErrorBody {
  timestamp: string;
  status: number;
  error: string;
  campos?: Record<string, string>;
}
