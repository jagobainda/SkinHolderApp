# dataservice/

Capa de acceso a datos. `repository/` encapsula las consultas de negocio
a SkinHolderAPI v2. `ItemsRepository` comparte y conserva el catálogo durante
la sesión autenticada.

`api/` contiene las interfaces Retrofit y los clientes públicos de Steam,
CSFloat y Buff. Los feeds JSON de CSFloat y Buff se leen en streaming con un
límite de 32 MiB descomprimidos y 200.000 entradas retenidas por lista.
`ExternalRepository` comparte el cambio EUR entre las dos listas y
`MarketPrices` aplica las coincidencias de nombre.
