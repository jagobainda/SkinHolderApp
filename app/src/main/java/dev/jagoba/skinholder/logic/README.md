# logic/

Lógica de negocio y casos de uso.

- `SteamPriceLogic` aplica el ritmo, los reintentos y el parseo de Steam.
- `RegistroPriceLogic` reúne los precios de Steam, CSFloat y Buff por posición
  para crear el registro.
- `PurchasePrice` interpreta los precios medios de alta y edición con «.» o «,»
  como separador decimal, sin separador de miles, y los muestra con el
  separador decimal del dispositivo.
