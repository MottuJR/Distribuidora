# Distribuidora

Sistema de gestión para una distribuidora: listas semanales de proveedores, pedidos, remitos, cuenta corriente, cobros, empleados y gastos.

Diseño: [docs/DISENO.md](docs/DISENO.md)

## Stack
- **Backend**: Java 21, Spring Boot 4.1, Spring Data JPA, PostgreSQL 16, Flyway, Spring Security + JWT, Apache POI (Excel) y PDFBox (remitos en PDF).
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

## Módulos implementados
- **Celular**: la app se adapta a pantallas chicas (menos de 768 px). Menú en panel lateral (botón ☰); tomar pedido, pedidos, clientes (con su cuenta corriente), lista de la semana y bultos abiertos se ven como listas en vez de tablas, con botones grandes y, al tomar pedido, el total y "Confirmar" fijos abajo. Las demás tablas se deslizan de costado.
- **Gastos** (solo el dueño): fecha, categoría (vienen cargadas combustible, sueldos y adelantos, alquiler, servicios, vehículo, impuestos, insumos, comida y viáticos, otros; se pueden agregar), detalle, monto y cómo se pagó (efectivo, transferencia con la cuenta opcional, otro). Total del período y por categoría. Un gasto no se borra: se **anula** con motivo y deja de contar.
- **Empleados** (solo el dueño; son los usuarios que no son clientes): cuando el gasto es de **Sueldos y adelantos** se elige el empleado y si es sueldo o adelanto, y se le pueden **descontar** las cosas que sacó y debe (queda el monto, lo descontado y lo que se le dio en mano). Lo que un empleado **saca del depósito** lo anotan el dueño o el depósito (desde Stock, botón del empleado, o desde su ficha): sale del stock y queda pendiente, valuado al costo (cada empleado tiene un margen opcional, hoy 0). El dueño decide cada vez: se lo descuenta al pagarle o lo **bonifica** (se lo regala; cuenta como gasto al costo en Reportes, "Consumos bonificados"); si fue un error se **anula** y vuelve al depósito. Si se anula un pago, lo que se había descontado vuelve a deberse. La ficha (también desde Usuarios) muestra lo que debe, lo cobrado y los adelantos del mes, sus pagos y lo que sacó, con un botón **Pagar** que arma el gasto.
- **Mi cuenta** (depósito y vendedores): cada empleado ve lo que le pagaron y lo que sacó, y qué está pendiente.
- **Reportes** (solo el dueño): período con atajos (esta semana, 4 semanas, este mes, 3 meses, este año) y agrupado por día, semana o mes. Totales (vendido, costo, ganancia y margen, gastos, **ganancia neta**, cobrado, pedidos, ticket promedio, clientes, depósito a costo). Pestañas: **Dinero** (por período: ganancia de ventas, con gastos y neto, o solo gastos; gastos por categoría; resultado del período vendido − costo − gastos = neto; cómo se cobró por efectivo/cuenta; por categoría y proveedor), **Productos** (ranking por $, ganancia, unidades o clientes, y tabla completa), **Clientes y vendedores**, y **Qué conviene**: para vender (más ganancia por unidad, bajaron de costo respecto de la lista anterior, plata parada en el depósito) y para comprar (se venden todas las semanas, más barato en otro proveedor con el ahorro posible, subieron de costo). Ventas = pedidos no cancelados por fecha de toma; se calculan al momento con SQL de solo lectura.
- **Nombre**: B&B (en `frontend/src/marca.ts`). Tocar el nombre arriba lleva al Inicio.
- **Inicio**: además del saludo, accesos a los módulos en tarjetas agrupadas por función (Ventas, Compras y depósito, Catálogo, Administración); cada usuario ve solo los de su rol.
- **Proveedores** y **categorías** (cada categoría puede tener su margen).
- **Listas de proveedores**: se sube el Excel de cada proveedor por separado y se ve una vista previa antes de importar: productos nuevos, cambios de precio, de nombre y de unidades por bulto, los que dejan de venir y las filas con error. Al confirmar queda **vigente** y la anterior de ese proveedor queda **retirada**. También se puede retirar a mano. Las listas no se borran: quedan en el historial.
- **Lector de Excel** (.xlsx/.xls): lee **todas las hojas** del archivo (el mayorista manda ALMACEN, BEBIDAS y LIMP Y PERF) y usa el nombre de la hoja como **rubro**. En cada hoja busca la fila de encabezados en las primeras 30 filas y ubica las columnas por su título, sin importar el orden: `Código de Barra`, `Descripción`, `Presentación`, `U. x Bulto` y `PRECIO`. Ignora las demás columnas (pallets, `PEDIDO` y `Stock CD`, que por pedido del dueño no se tiene en cuenta: se ofrece toda la lista). Guarda el costo con 4 decimales, como viene. Si el precio no tiene título, toma la última columna numérica. También acepta números con formato argentino (`3.725,58`). Un código de barras repetido, aunque esté en otra hoja, se informa como error.
- **Productos** (catálogo histórico): uno por proveedor y código de barras. Los productos nuevos entran con el nombre del Excel y quedan "a revisar". Se pueden revisar de a varios y asignarles una categoría. Si el proveedor les cambia el nombre, se conserva el nuestro y se muestra el del proveedor, con un botón para usarlo. Cada producto tiene su historial de costos.
- **Precios de venta**: costo + margen, con centavos. El margen sale del producto; si no tiene, de su categoría; si tampoco, el margen general (en Configuración, solo el dueño). El precio del bulto es el de la unidad por las unidades del bulto.
- **Clientes**: datos básicos (solo el nombre es obligatorio). Los cargan el dueño y el vendedor; el depósito solo los consulta. Cada cliente tiene su historial de pedidos.
- **Pedidos**: se toman sobre la lista de la semana, con buscador (nombre, presentación o código). Cada producto se pide en **bultos y/o unidades sueltas**: la unidad no se parte, y en el pedido se guarda todo en unidades. El precio queda congelado al tomarlo. Estados: pendiente (se puede editar, por ejemplo por faltantes) → entregado, o cancelado. Si la lista ya se retiró, las líneas existentes se pueden ajustar, pero no se pueden agregar productos de esa lista. El vendedor ve y edita solo sus pedidos. **Remito** imprimible ("X", no válido como factura), con o sin precios. Dueño y depósito ven además el **costo** (al proveedor, sin margen) y la **ganancia** de cada pedido, y los totales de lo filtrado: vendido, costo, ganancia y margen sobre el costo. Lo que se le paga al mayorista es el costo de la compra (bultos enteros), que está en Compras.
- **Bultos abiertos**: se suma lo que pidieron todos los clientes en la semana (pedidos no cancelados de las listas vigentes) y se pasa a bultos. Debajo del listado de Pedidos se ven los productos que no completan un bulto, con cuántas unidades faltan para cerrarlo (arriba los más cerca de cerrarse). Al tomar un pedido aparece el mismo cuadro contando lo que se está anotando, con un botón **Completar** que suma lo que falta al pedido del cliente, y cada línea muestra cómo queda el bulto en la semana.
- **Cierre de pedidos y compra al mayorista** (pantalla Compras, dueño y depósito): por cada proveedor con lista vigente se **cierra la toma de pedidos**; desde ahí no se pueden agregar productos de esa lista a los pedidos (lo ya pedido solo se puede bajar). Se arma la **compra sugerida**: lo pedido por todos los clientes, redondeado hacia arriba al bulto. Los bultos se ajustan producto por producto, viendo qué sobra (va a stock) o qué falta y en qué pedidos está. El **Excel para el proveedor** es el mismo archivo que mandó, con la columna `PEDIDO` completa en bultos (para eso se guarda el Excel original al importar cada lista; si no hay columna PEDIDO, se genera un Excel simple). Al **confirmar**, la compra queda fija (antes se puede **reabrir** la toma de pedidos).
- **Recepción de la mercadería** (en la compra confirmada, solo el dueño): se carga el **remito en PDF** del mayorista (Mariano Max) y se compara solo con lo comprado, buscando por código de barras; sin PDF se carga **a mano**. Se ve por producto lo que llegó y el precio del remito contra el de la lista. Si no vino algo que pidieron los clientes, el dueño **elige a qué pedidos sacárselo** (se puede deshacer; el pedido y su remito muestran "no vino del proveedor"). Lo que vino de más va **al depósito o se devuelve** (uno por uno o todo junto). Al cliente se le respeta el precio acordado; el costo pasa a ser el del remito. Los renglones que no están en la lista se avisan. Al **cerrar la recepción** lo que sobra entra al **stock del depósito** con el costo del remito y la compra queda **Recibida**.
- **Stock del depósito** (pantalla Stock, dueño y depósito): lo que hay guardado por producto, en unidades, con su valor a costo y a precio de venta. Al tomar un pedido hay una sección **Stock del depósito**, separada de la lista semanal: se vende solo lo que hay (no deja pasarse), sale del stock al guardar el pedido y vuelve si se baja la cantidad, se quita la línea o se cancela el pedido. Esas líneas no cuentan para la compra al proveedor. Se vende al precio de la lista de la semana si el producto viene en ella; si no, al costo con que entró más el margen. Ajustes a mano con motivo (conteo, rotura, consumo, mercadería que ya estaba) y **historial** de movimientos por producto.
- **Cobros**: efectivo y/o una o más transferencias, cada una a una **cuenta destino** (las carga el dueño en Cuentas) y con su **comprobante** (imagen o PDF, guardado en la base). Al entregar un pedido se ofrece cobrarlo; lo que no se cobra queda a cuenta. Un cobro no se borra: el dueño lo **anula** con un motivo y deja de contar. La pantalla Cobros muestra los totales del período en efectivo y por cuenta. El vendedor ve solo sus cobros.
- **Cuenta corriente**: saldo = pedidos entregados − cobros no anulados (se calcula al vuelo). Puede quedar deuda o saldo a favor. En Clientes se ve el saldo de cada uno y la deuda total, y la ficha de cada cliente muestra sus movimientos (debe/haber/saldo), sus pedidos y el botón para registrar un cobro.
- **Lista de la semana**: todas las listas vigentes juntas, con precio por unidad y por bulto. El dueño y el depósito ven además el costo y el margen aplicado, y si otro proveedor trae el mismo código más barato. El vendedor ve solo precios: el backend no le manda costos.

## Roles
`DUENO`, `DEPOSITO`, `VENDEDOR`, `CLIENTE`. Los permisos del frontend salen de `frontend/src/layout/navItems.ts`.
- **Dueño**: todo.
- **Depósito**: Lista de la semana, Pedidos (solo ver y el remito), Stock (solo cantidades: contar, ajustar, anotar lo que sacan los empleados; sin precios ni valores) y Mi cuenta. No ve compras, listas, proveedores, productos, categorías, clientes ni cobros, ni costos, márgenes o ganancias (el backend no se los manda).
- **Vendedor**: Lista de la semana, Pedidos (los suyos), Clientes, Cobros y Mi cuenta; sin costos.

## Tests
`cd backend && ./mvnw.cmd test` corre todo: unitarios, contexto completo y los de integración HTTP (`*IT`) contra un Postgres real con Testcontainers. Requiere Docker.
