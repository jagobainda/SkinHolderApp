# 0004 Buff prices and API v2

## Status

Accepted. Supersedes the previous market, zero-valued missing prices and
case-insensitive lookup decisions in [ADR 0003](0003-csfloat-public-price-list.md).

## Context

The official Buff163 API requires login and buff.market is a separate market.
CSGO Trader publishes a public Buff163 snapshot approximately every three hours.
The app can use its most recent snapshot without storing market credentials.
The v2 API records positions and market prices together.

## Decision

- Buff has its own unauthenticated OkHttp client with transparent gzip and a
  30-second timeout. It retries a network failure or HTTP 5xx once after five
  seconds. The client handles 503 explicitly to avoid an extra automatic
  retry when the response specifies a zero retry delay. Buff and CSFloat
  parse their lists independently from streams and
  share one EUR rate from CSFloat. Each third-party feed enforces a 32 MiB
  decompressed byte limit and a 200 000 retained-entry limit; duplicate
  internal JSON fields take the last value, and failure logs record only
  source, HTTP status and local category without third-party text. Missing
  rates or failed feeds leave the affected prices absent and write a Logcat
  entry.
- Buff uses USD from the lowest available listing and CSFloat uses USD cents.
  Convert with decimal arithmetic and round half-even to cents. Keep the Steam
  request policy in [ADR 0002](0002-steam-market-requests.md).
- Both lists look up the trimmed Steam market hash name by exact ordinal match
  first, then by a unique case-insensitive match. Spaces inside names are
  significant. Keep the first valid price for exact duplicate names.
- Retire the previous market. Buff is labeled by name in violet
  (`#9B7BF0`), after Steam and CSFloat. Render absent prices and totals as
  a dash (`—`).
- Write prices through one `POST /Registros` and use the returned totals. Read
  the latest record at `GET /Registros/last` and historical position details
  at `GET /Registros/{id}/precios`. Delete records and positions by ID on their
  respective routes. The server owns record totals and the position snapshots.
- Keep the catalog in memory for the authenticated session. Token refresh
  keeps the catalog. Logout, expiry and account deletion end its lifetime.

## Consequences

- Buff depends on an unofficial feed, so quotes may be several hours old or
  unavailable. Steam and CSFloat continue when Buff fails.
- These clients and SkinHolderAPI v2 must be deployed together.
