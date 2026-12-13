# ROYAL+ Economy Data Sources & UI Integration Contract

Status: research/adapter contract for PR #137. No provider API keys are committed here.

## Provider matrix

| Dataset | Primary provider | Endpoint | Authentication | Refresh / notes |
|---|---|---|---|---|
| Syrian official + parallel market FX | LiraScope | GET https://lirascope.syria-cloud.sy/api/v1/rates/latest?lang=ar | None | 60/min and 1,200/hour per shared public IP. Values are **new SYP per one currency unit**. |
| Syrian FX history | LiraScope | GET /api/v1/rates/history (see provider docs for query params) | None | Newest first; use provider timestamps. |
| FX reference rates and history | Frankfurter v2 | GET https://api.frankfurter.dev/v2/rates?base=USD&quotes=EUR,GBP,TRY,SAR,AED,EGP,KWD,JOD,IQD,QAR,CHF,JPY,CNY | None | Institutional reference rates; daily / provider publication cadence, not live cash-exchange quotes. Time-series via from/to/group. |
| Gold, silver, platinum, palladium, copper | goldApi.dev | GET https://goldapi.dev/api/v1/price/{SYMBOL}/{CURRENCY}; karat endpoint documented separately | Free API key in X-API-Key header | Free 100 requests/hour, no card; commercial use allowed with visible goldapi.dev link near prices. No redistribution/resale of raw data. |
| Crypto | LiraScope | GET https://lirascope.syria-cloud.sy/api/v1/crypto/latest?lang=ar | None | Read actual JSON shape from docs; never assume a nested data.data array. |
| Gold priced in Syrian pounds | Derived locally | USD metal quote × LiraScope USD/SYP quote | None beyond providers | Show calculation label and use same quote timestamps; don't imply it is a local jeweller's retail price. |
| Brent | UKOilWatch | GET https://ukoilwatch.com/api/v1/brent | None | No key, reasonable use; ~15-minute lag; source is Yahoo Finance Brent front-month futures. Attribution: UKOilWatch and underlying source. |
| Brent daily history | UKOilWatch | GET https://ukoilwatch.com/api/v1/brent-eia-daily | None | EIA Europe Brent Spot Price daily series. Distinguish spot history from futures quote. |
| WTI, natural gas, Henry Hub / Waha | OilPriceAPI (optional fallback) | GET https://api.oilpriceapi.com/v1/prices/latest?by_code=WTI_USD,NATURAL_GAS_USD,NATURAL_GAS_WAHA | Bearer API key | 50 requests/day free after 7-day trial, no card. Key required. Provider states it grants no rights to source data; **do not display publicly until dataset rights are confirmed**. |
| UK retail petrol/diesel | UKOilWatch | GET https://ukoilwatch.com/api/v1/prices | None | Weekly UK retail data only; label geography and update cadence. Not Syria pump prices. |

## Required source semantics

### LiraScope
Base URL: https://lirascope.syria-cloud.sy/api/v1
- /rates/latest returns cbsRates and marketRates separately. Each row includes currency, buy, sell, mid, timestampUtc, isManualOverride, isCalculated.
- cbsRates = Central Bank of Syria official prices; marketRates = parallel-market prices.
- Amounts are new Syrian pounds (SYP-new) per one unit of foreign currency. Old-pound display = new-pound amount × 100.
- The API docs list 29 currencies. Requesting a currencies filter is optional; avoid a hard-coded partial list if all currencies are wanted.
- Public no-key limit is shared per public IP; use app/server cache and avoid polling every screen/device independently.
- Public data endpoints include /rates/*, /crypto/*, /gold/*, /silver/*.

### Frankfurter
- /v2/rates returns a JSON array, not a {rates:{...}} object. Each item has date, base, quote, rate.
- It is a reference blend from central-bank/institutional sources, not a real-time exchange kiosk.
- Conversion is calculated as amount × pair rate; pair route is /v2/rate/{base}/{quote}.
- Historical ranges use from and to; weekly/monthly grouping can reduce payload.

### goldApi.dev
- Base URL https://goldapi.dev/api/v1
- /price/{metal}/{currency}; example /price/XAU/USD. Response example includes symbol, name, currency, unit, price, gram, karat, updatedAt.
- Free quota 100 requests/hour; commercial use requires visible link attribution near prices.
- Free tier includes spot metal prices and currency exchange rates; history is a separate endpoint/limit. Don't claim historical charts are free until checked against plan docs.

### UKOilWatch
- /api/v1/brent: current Brent front-month futures, ~15-minute lag; source Yahoo Finance.
- /api/v1/brent-eia-daily: EIA daily Brent spot historical series.
- API is free, no key, reasonable use, attribution requested; payload includes underlying source.
- Do not label Brent futures as EIA spot or vice versa.

## UI contract for the screen being prepared

Every quote should expose:
- id/symbol, localized name, numeric value, currency, unit, provider, source observation timestamp, fetched timestamp, freshness state, geography/market type, and whether it is reference / official / parallel / calculated.
- For Syrian FX, render separate official and parallel-market groups; show buy/sell/mid, not just one number.
- For SYP old/new, label denomination on every value. Conversion factor is exactly 100.
- For local gold prices calculated from USD spot × parallel USD/SYP, visibly mark it as calculated indicative price, not a local jeweller quote. If timestamps differ materially, suppress the converted figure or mark it stale.
- For Brent, show USD/barrel and distinguish front-month futures from daily EIA spot history.
- Never display missing, stale, zero-defaulted, demo, or guessed values as live.
- Include visible source attribution where required (especially goldApi.dev).
- Last-updated time is source observation time, not app fetch time. Show both if useful.

## Caching and request budget

- LiraScope: cache shared snapshot for at least 5–15 minutes; no per-card/per-widget polling.
- Frankfurter: cache at least until next normal daily publication; do not poll every few minutes.
- goldApi.dev: batch metal requests if supported; with 100/hour, target one refresh every 30–60 minutes for a shared snapshot.
- UKOilWatch: cache at least 5 minutes; source data itself updates less frequently.
- OilPriceAPI: 50 requests/day free; batch benchmarks in one call and use a server-side secret if eventually approved.
- On provider failure keep last-good snapshot with stale badge and original source timestamp. Never overwrite valid cache with empty/invalid response.

## Outstanding before production
1. Verify actual live response bodies and field names for every endpoint from runtime tests.
2. Check terms/redistribution rights for each source and the precise app distribution model.
3. Confirm whether a small secure proxy is available for API-key providers; never embed secret keys in the APK.
4. Confirm no-cost source for WTI and natural gas with public-display rights; otherwise show unavailable.
5. Implement contract tests for stale values, timestamps, currency conversions, denomination and provider outages.
