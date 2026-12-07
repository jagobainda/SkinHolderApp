# views/

Fragments, adaptadores y ViewModels organizados por pantalla.

- `home/` muestra el último registro, la latencia y la varianza.
- `registros/` crea, lista y borra registros y muestra sus cantidades y precios
  medios históricos.
- `useritems/` permite crear, editar y borrar posiciones. El selector filtra
  fuera del hilo principal y usa un `RecyclerView` para el catálogo.
