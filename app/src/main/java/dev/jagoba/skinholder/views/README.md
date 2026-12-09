# views/

Fragments, adaptadores y ViewModels organizados por pantalla.

- `home/` muestra el último registro, la latencia y la varianza.
- `registros/` crea, lista y borra registros y muestra sus cantidades y precios
  medios históricos.
- `useritems/` permite crear, editar y borrar posiciones. El selector filtra
  fuera del hilo principal y usa un `RecyclerView` para el catálogo. La lista
  y el selector buscan con `ItemSearch`: cada palabra de la consulta debe
  aparecer en el nombre sin símbolos ni espacios, en cualquier orden.
  El desplegable de alta se abre expandido y se desplaza entero; mientras se
  toca el catálogo no se puede arrastrar, para que el gesto mueva la lista y
  no lo cierre. Se cierra arrastrando desde la cabecera.
