# models/

Objetos de datos y DTO de SkinHolderAPI v2.

- `auth/` contiene los cuerpos de autenticación.
- `items/` contiene el catálogo, las posiciones y sus cuerpos de alta y edición.
- `registros/` modela el alta atómica, los totales y el detalle histórico.
- `dashboard/` adapta los datos de inicio para Steam, CSFloat y Buff.
- Los precios y totales en euros usan `BigDecimal?`. El valor `null`
  representa un importe ausente.
