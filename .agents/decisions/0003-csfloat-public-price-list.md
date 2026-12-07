# 0003 CSFloat public price list

## Status

Superseded by 0004 for the former market, zero-valued missing prices and
case-insensitive name lookup. The CSFloat download and failure policy remains
accepted.

## Context

Registros used to ask SkinHolderAPI (`POST ApiQuery/GetCSFloatPrices`) for
CSFloat prices; the backend called `GET /api/v1/listings` with API keys. Checks
against CSFloat on 2026-12-06:

| Request | Result |
| --- | --- |
| `GET /api/v1/listings?market_hash_name=…` without an API key | 403 `You need to be logged in to search listings` |
| `GET /api/v1/listings/price-list`, no auth | 200, array of about 28 500 `{market_hash_name, quantity, min_price}`, `min_price` in USD cents, about 2.6 MB raw and 310 KB gzip |
| `GET /api/v1/meta/exchange-rates`, no auth | 200, `{"data":{"eur":…,"usd":1,…}}`, USD base |
| Both endpoints with OkHttp's default headers | 200 |

- `price-list` is served from the Cloudflare cache (`cf-cache-status: HIT`) and
  can be up to about 60 minutes old; the user accepts that.
- `listings` needs a key and one request per item; `history/<name>/sales` and
  `/graph` are public but per item and limited to a 500-request bucket.

## Decision

- [CSFloatApi](../../app/src/main/java/dev/jagoba/skinholder/dataservice/api/CSFloatApi.kt)
  downloads `exchange-rates` and `price-list` once per Registros query,
  directly from the app, without SkinHolderAPI or API keys.
  `ExternalApiService` and the backend call were removed.
- It uses its own `OkHttpClient` with a 30 s call timeout and no
  `AuthInterceptor` or `TokenAuthenticator`, so the bearer token never reaches
  a third party and a CSFloat 401 cannot expire the session. No browser
  headers; OkHttp negotiates gzip.
- The EUR price is `round(min_price × eur) / 100` with `kotlin.math.round`,
  in a `TreeMap` with `String.CASE_INSENSITIVE_ORDER` keyed by the trimmed
  name, so `RegistrosViewModel` only trims its lookup and does not depend on
  `dataservice/api`. The first valid duplicate wins. Entries that are not
  objects, lack a name, have a non-positive or non-numeric `min_price` or a
  non-finite converted price are skipped.
- Any failure (network, non-2xx, timeout, invalid JSON, missing or
  non-positive `eur`) yields an empty map and a log entry; the query goes on
  with Steam and GamerPay and missing items get price 0. No fixed fallback
  rate and no retries: the user can repeat the query. Cancellation cancels
  the OkHttp call and propagates.
- The body is parsed with Gson from the response stream, not `org.json`:
  the `android.jar` stubs throw in JVM tests and adding a JSON test
  dependency was not wanted.
- Rejected: `listings` with an API key (key distribution, one request per
  item), keeping the backend proxy, paid APIs (cs2.sh, steamdataapi,
  cspriceapi) and the per-item `history` endpoints.

## Consequences

- Prices can lag CSFloat by up to the Cloudflare cache age.
- Each query downloads about 310 KB compressed even for small inventories.
- If CSFloat removes or protects `price-list`, CSFloat totals become 0 until
  a new source is chosen.
