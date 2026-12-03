# Despliegue de prueba (gratis): Supabase + Render

Para que el dueño pruebe el sistema desde cualquier lado, sin pagar:

| Parte | Dónde | Limitación del plan gratis |
|---|---|---|
| Base de datos (Postgres) | Supabase | Si nadie entra en 7 días, el proyecto se pausa: se reactiva con un clic en el panel de Supabase. |
| Backend (Java) | Render, servicio web en Docker | Se duerme a los 15 minutos sin uso: la primera entrada tarda ~1 minuto en despertar. |
| Página (React) | Render, sitio estático | Ninguna. |

Todo lo de Render está en `render.yaml` (en la raíz del repo). El backend corre con el perfil `prod`
(`backend/src/main/resources/application-prod.yml`), en hora de Argentina, y Flyway crea las tablas
solo la primera vez que arranca.

## 1. Base de datos en Supabase

1. Entrar a https://supabase.com y crear la cuenta (con GitHub).
2. **New project**:
   - Name: `bb-distribuidora`.
   - Database password: generar una y **guardarla** (se necesita en el paso 2).
   - Region: **East US (North Virginia)**, la misma zona que el backend en Render.
3. Cuando termine de crearse, tocar **Connect** (arriba) y elegir **Session pooler**. De ahí se usan:
   - host: algo como `aws-0-us-east-1.pooler.supabase.com`
   - user: algo como `postgres.abcdefghijklmnop`
   - port: `5432`, database: `postgres`

   (La conexión "Direct" no sirve desde Render porque usa IPv6.)

## 2. Backend y página en Render

1. Entrar a https://render.com y crear la cuenta con GitHub, dándole acceso al repo `Distribuidora`.
2. **New > Blueprint**, elegir el repo. Render lee `render.yaml` y propone dos servicios:
   `bb-distribuidora-api` (backend) y `bb-distribuidora` (página).
3. Completar lo que pide:
   - `DB_HOST`: el host del Session pooler.
   - `POSTGRES_USER`: el user del Session pooler (`postgres.xxxx`).
   - `POSTGRES_PASSWORD`: la contraseña de la base del paso 1.
4. **Apply**. El backend tarda unos 5–10 minutos la primera vez (compila con Maven); la página, 1–2.
5. Revisar las direcciones que dio Render. Si no son exactamente
   `https://bb-distribuidora-api.onrender.com` y `https://bb-distribuidora.onrender.com`
   (puede pasar si el nombre ya estaba usado):
   - en el backend, **Environment** > `CORS_ALLOWED_ORIGINS` = la dirección de la página;
   - en la página, **Environment** > `VITE_API_BASE_URL` = la dirección del backend, y
     **Manual Deploy** para que se vuelva a construir con ese valor.

## 3. Primer ingreso

1. Entrar a la dirección de la página (la primera vez puede tardar ~1 minuto mientras despierta el backend).
2. Ingresar con el usuario inicial `admin@distribuidora.local` / `changeme123`.
3. **Cambiar esa contraseña en seguida** (Usuarios > editar), porque está en el repo. Crear ahí los usuarios
   reales (dueño, vendedores, depósito).
4. La base arranca vacía: se cargan proveedores, la lista de la semana, clientes, socios y cuentas.

## Actualizaciones

Cada push a `main` vuelve a desplegar solo el backend y la página. Las migraciones de Flyway nuevas se
aplican al arrancar.

## Cuando se pase a algo pago

Lo mismo funciona en Railway (el `backend/Dockerfile` sirve tal cual; la base puede seguir en Supabase o
pasar a la de Railway) o en un servidor propio con Docker. Variables que necesita el backend:
`DB_HOST`, `DB_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `JWT_SECRET` (larga y al azar),
`CORS_ALLOWED_ORIGINS` (la dirección de la página) y, si la base no usa SSL, `DB_SSLMODE=disable`.
La página necesita `VITE_API_BASE_URL` al construirse.
