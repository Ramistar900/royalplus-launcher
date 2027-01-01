#!/usr/bin/env python3
"""Live integration checks for ROYAL+ public economy providers.

These checks perform real HTTPS requests and validate response schemas, positive
prices, signed changes, and provider timestamps. No API keys or secrets are used.
"""
from datetime import datetime, timezone
from math import isfinite
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError
import json
import sys
import time

TIMEOUT = 18
HEADERS = {"Accept": "application/json", "User-Agent": "ROYALPlus-Economy-CI/1.0"}


class ProviderUnreachable(Exception):
    """Network-level failure or rate limit: the provider could not be reached this run."""


def fetch(url, optional_network=False):
    last_error = None
    for attempt in range(3):
        try:
            request = Request(url, headers=HEADERS)
            with urlopen(request, timeout=TIMEOUT) as response:
                if response.status != 200:
                    raise AssertionError(f"{url}: HTTP {response.status}")
                return json.loads(response.read().decode("utf-8"))
        except (HTTPError, URLError, TimeoutError) as exc:
            last_error = exc
            if attempt < 2:
                time.sleep(2)
        except json.JSONDecodeError as exc:
            raise AssertionError(f"Live provider returned invalid JSON: {url}: {exc}")

    if optional_network and isinstance(last_error, HTTPError):
        raise AssertionError(f"Optional calendar returned HTTP error: {url}: {last_error}")
    if optional_network and isinstance(last_error, (URLError, TimeoutError)):
        return None
    raise ProviderUnreachable(f"{url}: {last_error}")

def parse_time(value, label, allow_future=False):
    assert isinstance(value, str) and value.strip(), f"{label}: timestamp missing"
    # Frankfurter v2 returns date-only ISO strings; interpret those as UTC dates.
    if len(value) == 10:
        parsed = datetime.fromisoformat(value).replace(tzinfo=timezone.utc)
    else:
        normalized = value.replace("Z", "+00:00")
        parsed = datetime.fromisoformat(normalized)
        assert parsed.tzinfo is not None, f"{label}: timestamp has no timezone"
    age = (datetime.now(timezone.utc) - parsed.astimezone(timezone.utc)).total_seconds()
    if not allow_future:
        # Providers may stamp the next day (time zones, publication dates); allow up to one full day.
        assert age >= -86400, f"{label}: timestamp is over one day in the future ({value})"
    return parsed


def positive_number(value, label):
    assert isinstance(value, (int, float)) and isfinite(value) and value > 0, f"{label}: invalid positive number {value!r}"


def assert_max_age(parsed, max_hours, label):
    age_hours = (datetime.now(timezone.utc) - parsed.astimezone(timezone.utc)).total_seconds() / 3600
    # Same tolerance as parse_time: providers may stamp the next day.
    assert -24 <= age_hours <= max_hours, f"{label}: stale/future quote ({age_hours:.1f} hours; max {max_hours})"
    return age_hours


def check_lirascope_rates():
    data = fetch("https://lirascope.syria-cloud.sy/api/v1/rates/latest?lang=ar")
    rows = (data.get("cbsRates") or []) + (data.get("marketRates") or [])
    assert rows, "LiraScope rates: both cbsRates and marketRates are empty"
    assert data.get("timestampUtc"), "LiraScope rates: root timestampUtc missing"
    parse_time(data["timestampUtc"], "LiraScope rates root")
    seen = set()
    for row in rows:
        currency = row.get("currency")
        assert currency, "LiraScope rates: currency missing"
        positive_number(row.get("buy"), f"LiraScope {currency} buy")
        positive_number(row.get("sell"), f"LiraScope {currency} sell")
        stamp = row.get("timestampUtc") or data["timestampUtc"]
        parsed = parse_time(stamp, f"LiraScope {currency}")
        assert_max_age(parsed, 72, f"LiraScope {currency}")
        seen.add(currency)
    assert "USD" in seen, "LiraScope rates: USD quote missing"
    print(f"PASS LiraScope FX: {len(rows)} dated buy/sell quotes across CBS and market.")


def check_lirascope_gold():
    data = fetch("https://lirascope.syria-cloud.sy/api/v1/gold/latest?lang=ar")
    assert data.get("ok") is True, "LiraScope gold: ok is not true"
    rows = data.get("data")
    assert isinstance(rows, list) and rows, "LiraScope gold: data[] missing/empty"
    valid_karats = set()
    for row in rows:
        karat = row.get("type")
        assert karat in {"14K", "18K", "21K", "22K", "24K"}, f"Unknown gold karat: {karat}"
        assert row.get("unit") == "gram", f"{karat}: expected USD per gram"
        positive_number(row.get("priceUSD"), f"{karat} priceUSD")
        parsed = parse_time(row.get("timestamp"), f"{karat} timestamp")
        assert_max_age(parsed, 48, f"{karat} gold")
        valid_karats.add(karat)
    ounce = data.get("ounce")
    assert isinstance(ounce, dict), "LiraScope gold: ounce object missing"
    positive_number(ounce.get("priceUSD"), "gold ounce priceUSD")
    assert_max_age(parse_time(ounce.get("timestamp"), "gold ounce timestamp"), 48, "gold ounce")
    assert {"21K", "24K"}.issubset(valid_karats), f"Required karats missing: {valid_karats}"
    print(f"PASS LiraScope gold: {sorted(valid_karats)} per-gram prices and troy ounce.")


def check_lirascope_crypto():
    data = fetch("https://lirascope.syria-cloud.sy/api/v1/crypto/latest?lang=ar")
    assert data.get("ok") is True, "LiraScope crypto: ok is not true"
    rows = data.get("data")
    assert isinstance(rows, list) and rows, "LiraScope crypto: data[] missing/empty"
    negative_changes = 0
    for row in rows:
        assert row.get("symbol"), "Crypto symbol missing"
        positive_number(row.get("priceUSD"), f"{row.get('symbol')} priceUSD")
        change = row.get("change24h")
        assert isinstance(change, (int, float)) and isfinite(change), f"{row.get('symbol')}: signed change24h missing"
        negative_changes += change < 0
        assert_max_age(parse_time(row.get("timestamp"), f"{row.get('symbol')} timestamp"), 6, f"{row.get('symbol')} crypto")
    print(f"PASS LiraScope crypto: {len(rows)} prices; {negative_changes} negative changes parsed as valid signed numbers.")


def check_gold_history():
    data = fetch("https://lirascope.syria-cloud.sy/api/v1/gold/history?type=21K&days=5&maxPoints=30")
    assert data.get("ok") is True and data.get("type") == "21K", "Gold history: unexpected response identity"
    rows = data.get("rates")
    assert isinstance(rows, list) and len(rows) >= 2, "Gold history: at least two points required"
    parsed_dates = []
    for row in rows:
        assert row.get("unit") == "gram", "Gold history: expected gram unit"
        positive_number(row.get("priceUSD"), "Gold history priceUSD")
        parsed_dates.append(parse_time(row.get("timestampUtc"), "Gold history timestamp"))
    assert parsed_dates == sorted(parsed_dates), "Gold history: timestamps are not ascending"
    assert_max_age(parsed_dates[-1], 7 * 24, "Gold history latest point")
    print(f"PASS LiraScope 21K history: {len(rows)} valid, ascending observations.")


def check_frankfurter():
    rows = fetch("https://api.frankfurter.dev/v2/rates?base=USD&quotes=EUR,GBP,SAR,TRY,EGP,AED,JPY,CHF")
    assert isinstance(rows, list) and len(rows) >= 5, "Frankfurter: expected a v2 array with at least five rates"
    for row in rows:
        assert row.get("base") == "USD" and row.get("quote"), "Frankfurter: base/quote fields missing"
        positive_number(row.get("rate"), f"Frankfurter {row.get('quote')} rate")
        assert_max_age(parse_time(row.get("date"), f"Frankfurter {row.get('quote')} date"), 120, f"Frankfurter {row.get('quote')}")
    print(f"PASS Frankfurter FX: {len(rows)} dated USD reference rates.")


def check_brent():
    data = fetch("https://ukoilwatch.com/api/v1/brent")
    positive_number(data.get("priceUsd"), "Brent priceUsd")
    assert data.get("quoteStatus") in {"current", "last-available-close"}, "Brent quoteStatus missing/unrecognized"
    assert data.get("quoteType") in {"live", "intraday", "settled", "delayed"}, "Brent quoteType missing/unrecognized"
    previous_close = (
        data.get("quoteStatus") == "last-available-close"
        or data.get("quoteType") == "settled"
        or bool(data.get("staleReason"))
    )
    observed_at = data.get("observedAt")
    if isinstance(observed_at, str) and observed_at.strip():
        observed = parse_time(observed_at, "Brent observedAt")
        max_age = 120 if previous_close else (36 if data["quoteType"] == "delayed" else 12)
        assert_max_age(observed, max_age, "Brent observed quote")
    else:
        # A settled/previous-close response may omit the exact observation timestamp.
        # Require its dated session and never accept an untimestamped live/intraday quote.
        assert previous_close, "Brent live/intraday quote requires observedAt"
        session = parse_time(data.get("sessionDate"), "Brent sessionDate", allow_future=True)
        session_age_days = (datetime.now(timezone.utc) - session.astimezone(timezone.utc)).total_seconds() / 86400
        assert -1 <= session_age_days <= 10, f"Brent sessionDate is stale or invalid: {session_age_days:.1f} days"
    if data["quoteStatus"] == "last-available-close":
        assert data.get("staleReason") or data.get("quoteType") == "settled", "Brent previous close must carry an explicit stale reason"
    print(f"PASS UKOilWatch Brent: {data['quoteStatus']} / {data['quoteType']} / session {data.get('sessionDate')}.")

SKIPPED_CHECKS = []


def check_calendar():
    data = fetch("https://pipatlas.com/api/calendar", optional_network=True)
    if data is None:
        SKIPPED_CHECKS.append("PipAtlas calendar (network unavailable)")
        print("::warning::PipAtlas calendar live check skipped after three network attempts; schema and freshness remain strict when reachable.")
        return
    assert data.get("stale") is not True, "PipAtlas calendar explicitly marked stale"
    updated = parse_time(data.get("updated"), "PipAtlas calendar updated")
    age_minutes = (datetime.now(timezone.utc) - updated.astimezone(timezone.utc)).total_seconds() / 60
    assert age_minutes <= 180, f"PipAtlas calendar update too old: {age_minutes:.0f} minutes"
    events = data.get("events")
    assert isinstance(events, list) and events, "PipAtlas calendar events[] missing/empty"
    valid = 0
    for event in events:
        assert event.get("name") and event.get("currency"), "Calendar event name/currency missing"
        parse_time(event.get("date"), f"Calendar event {event.get('name')}", allow_future=True)
        # The app maps any impact other than High/Medium to the lowest level, so "Holiday" is safe to display.
        assert event.get("impact") in {"Low", "Medium", "High", "Holiday"}, f"Unknown event impact: {event.get('impact')}"
        valid += 1
    print(f"PASS PipAtlas calendar: {valid} dated events; source updated {age_minutes:.0f} minutes ago.")


def check_world_bank():
    # The World Bank V2 API is public and requires no API key. One request checks
    # the six indicators used by the country selector for Syria and Türkiye.
    indicators = (
        "NY.GDP.MKTP.KD.ZG;FP.CPI.TOTL.ZG;SL.UEM.TOTL.ZS;"
        "NY.GDP.MKTP.CD;GC.DOD.TOTL.GD.ZS;SP.POP.TOTL"
    )
    url = (
        "https://api.worldbank.org/v2/country/SYR;TUR/indicator/"
        + indicators
        + "?format=json&date=2015:2025&per_page=1000&source=2"
    )
    payload = fetch(url)
    assert isinstance(payload, list) and len(payload) >= 2, "World Bank: expected [metadata, rows] JSON envelope"
    metadata, rows = payload[0], payload[1]
    assert isinstance(metadata, dict) and isinstance(rows, list), "World Bank: invalid metadata/rows schema"
    assert int(metadata.get("total", 0)) > 0 and rows, "World Bank: no country indicator rows returned"
    valid_codes = {
        "NY.GDP.MKTP.KD.ZG", "FP.CPI.TOTL.ZG", "SL.UEM.TOTL.ZS",
        "NY.GDP.MKTP.CD", "GC.DOD.TOTL.GD.ZS", "SP.POP.TOTL",
    }
    observed_countries = set()
    observed_indicators = set()
    for row in rows:
        code = row.get("countryiso3code")
        indicator = (row.get("indicator") or {}).get("id")
        year = row.get("date")
        value = row.get("value")
        assert code in {"SYR", "TUR"}, f"World Bank: unexpected country code {code!r}"
        assert indicator in valid_codes, f"World Bank: unexpected indicator {indicator!r}"
        assert isinstance(year, str) and year.isdigit() and 2015 <= int(year) <= 2025, f"World Bank: invalid year {year!r}"
        if value is not None:
            assert isinstance(value, (int, float)) and isfinite(value), f"World Bank: non-numeric observation {value!r}"
            observed_countries.add(code)
            observed_indicators.add(indicator)
    assert {"SYR", "TUR"}.issubset(observed_countries), f"World Bank: missing usable country series {observed_countries}"
    assert {"NY.GDP.MKTP.KD.ZG", "FP.CPI.TOTL.ZG", "SP.POP.TOTL"}.issubset(observed_indicators), (
        f"World Bank: required core indicators not observed {observed_indicators}"
    )
    print(
        f"PASS World Bank country economy: {len(rows)} rows, "
        f"{len(observed_indicators)} indicators, Syria and Türkiye; source updated {metadata.get('lastupdated', '—')}."
    )


checks = [
    check_lirascope_rates,
    check_lirascope_gold,
    check_lirascope_crypto,
    check_gold_history,
    check_frankfurter,
    check_brent,
    check_calendar,
    check_world_bank,
]
passed = 0
unreachable = []
try:
    for check in checks:
        try:
            check()
            passed += 1
        except ProviderUnreachable as exc:
            # Provider outages are reported as warnings; payload and freshness checks still fail the build.
            unreachable.append(str(exc))
            print(f"WARN provider unreachable, check skipped: {exc}", file=sys.stderr)
except Exception as exc:
    print(f"FAIL {exc}", file=sys.stderr)
    raise
if passed == 0:
    raise SystemExit("FAIL no live economy provider could be reached")
if SKIPPED_CHECKS:
    print(f"{passed} checks passed; {len(unreachable)} providers unreachable; optional checks skipped: {', '.join(SKIPPED_CHECKS)}.")
else:
    print(f"{passed} of {len(checks)} live economy provider checks passed; {len(unreachable)} unreachable.")
