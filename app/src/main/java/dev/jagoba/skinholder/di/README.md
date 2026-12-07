# di/

Módulos de inyección de dependencias de Hilt.

- `AppModule` vincula repositorios y servicios de lógica. El catálogo usa
  el ciclo de vida de la sesión autenticada.
- `NetworkModule` configura Retrofit y OkHttp para SkinHolderAPI. El conversor
  Gson de negocio incluye `null` en los cuerpos JSON. Los clientes públicos
  de los mercados mantienen sus propios transportes.
