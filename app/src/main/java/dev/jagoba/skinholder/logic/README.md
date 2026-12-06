# logic/

Lógica de negocio y casos de uso.

- Cada clase orquesta uno o más repositorios/APIs para resolver una operación de negocio.
- `SteamPriceLogic`: consulta de precios del mercado de Steam con limitador de ritmo, reintentos ante 429 y errores transitorios, y parseo del precio.
- Los ViewModels consumen esta capa, nunca acceden directamente a `dataservice/`.
