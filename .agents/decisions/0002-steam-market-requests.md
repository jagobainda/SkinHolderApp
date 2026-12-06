# 0002 Steam market price requests

## Status

Accepted.

## Context

SkinHolderAPI no longer proxies Steam prices, so the app calls Steam
`market/priceoverview` directly. Measurements against Steam on 2026-12-06:

| Request | Result |
| --- | --- |
| Android `HttpsURLConnection` with default headers (`Dalvik/2.1.0` User-Agent) | 200 |
| Android with a custom User-Agent | 429 |
| .NET `HttpClient` with no headers | 200 |
| .NET with `User-Agent` and `Accept` together, or a Chrome User-Agent | 429 |
| `User-Agent: SkinHolderAPI/1.0`, sent by the removed backend proxy | 429 |
| 21st request within 60 s from one IP | 429 |

- A WAF answers 429 with body `null` based on the header and TLS fingerprint.
- The limit is 20 requests per 60 s per IP. Access recovers 60 s after the
  first request of the window; 429 responses do not consume quota and carry no
  `Retry-After`.
- Users behind a shared IP (NAT, carrier-grade NAT, other SkinHolder clients)
  share that quota.
- `lowest_price`, `median_price` or `volume` can be missing and the body can
  be `"success":false`. Prices use the EUR format `0,03€`, `25,--€`,
  `1.234,56€`.

## Decision

- [SteamPriceApi](../../app/src/main/java/dev/jagoba/skinholder/dataservice/api/SteamPriceApi.kt)
  uses `HttpsURLConnection` without adding or changing any header, with 15 s
  connect and read timeouts. OkHttp and Retrofit are not used for Steam because
  their fingerprint was not verified.
- [SteamPriceLogic](../../app/src/main/java/dev/jagoba/skinholder/logic/SteamPriceLogic.kt)
  is a singleton that serializes requests and keeps at least 3 400 ms between
  request starts on a monotonic clock, so no 60 s window holds more than 18
  requests, retries included.
- A 429 waits 65 s and retries the same item, at most 3 waits. Any other
  status, timeout or network error is transient: at most 3 attempts 5 s apart.
  An item makes at most 6 requests. Cancellation always propagates.
- A price from `lowest_price` is a success, even after retries. A fallback to
  `median_price` or no price at all (`price = -1`) is a warning. Exhausted
  retries are an error.
- Rejected: the internal API of the new market (`GET /market/actions?q=Search&qp=[…]`
  with header `x-valve-request-type: queryAction`, and
  `/market/orderbook?q=Load`). It works but is undocumented, returns USD
  without a session and cannot request several exact names at once, so it adds
  nothing over `priceoverview`.
- Rejected: third-party feeds such as `prices.csgotrader.app/latest/steam.json`.
  They publish daily USD sale averages, not the lowest listing, and the user
  wants prices straight from Steam.

## Consequences

- A large inventory takes at least 3.4 s per item and longer when Steam rate
  limits the IP.
- Adding headers or switching the Steam client to OkHttp can trigger the WAF.
- Shrinking the interval or the 65 s wait can exhaust the per-IP quota.
