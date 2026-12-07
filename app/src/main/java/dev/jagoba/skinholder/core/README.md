# core/

Clases base y contratos compartidos de la aplicación.

- `BaseViewModel`: ViewModel genérico con `StateFlow` para gestión de estado UI.
- Aquí se añadirán interfaces base, clases abstractas y utilidades de arquitectura comunes a todas las capas.

- `AuthSessionManager`: mantiene el ciclo de vida de la sesión autenticada
  a través de la renovación del token. Los datos asociados a la sesión se
  invalidan al cerrarla.
