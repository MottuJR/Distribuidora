# Distribuidora

Sistema de gestión para una distribuidora: listas semanales de proveedores, pedidos, remitos, cuenta corriente, cobros, empleados y gastos.

Diseño: [docs/DISENO.md](docs/DISENO.md)

## Stack
- **Backend**: Java 21, Spring Boot 4.1, Spring Data JPA, PostgreSQL 16, Flyway, Spring Security + JWT.
- **Frontend**: React 19 + TypeScript + Vite, Ant Design 6, React Router 7, Axios, Recharts.

Base tomada del ERP de panadería (`MottuJR/ERP`): se conservaron usuarios, roles, JWT y auditoría; se sacaron los módulos de panadería.

## Puertos
Distintos a los del ERP de panadería para poder correr los dos a la vez:

| Servicio | Puerto |
|---|---|
| Postgres | 5433 |
| Backend | 8081 |
| Frontend | 5174 |

## Levantar en desarrollo
1. Docker Desktop corriendo → `docker compose up -d` (copiar `.env.example` a `.env` la primera vez).
2. `cd backend && ./mvnw.cmd spring-boot:run` (Flyway migra solo). No tiene hot-reload: después de tocar Java, reiniciarlo.
3. `cd frontend && npm install && npm run dev` → http://localhost:5174

Usuario inicial (solo desarrollo): `admin@distribuidora.local` / `changeme123`.

## Roles
`DUENO`, `DEPOSITO`, `VENDEDOR`, `CLIENTE`. Los permisos del frontend salen de `frontend/src/layout/navItems.ts`.

## Tests
`cd backend && ./mvnw.cmd test` (unitarios + contexto completo con Testcontainers). Los de integración HTTP (`*IT`) se corren con `./mvnw.cmd test -Dtest='*IT'`. Requieren Docker.
