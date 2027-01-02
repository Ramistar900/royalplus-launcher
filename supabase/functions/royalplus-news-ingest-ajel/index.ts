import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const PUBLISHABLE_KEY = "sb_publishable_rltTQCQ_SlGkj_eRecMVaQ_gu-Sw_bW";
const MAX_ITEMS = 60;
const MIN_FETCH_INTERVAL_SECONDS = 600;
const SOURCE_POLICIES = [
  { url: "https://ajel.sa/rss.xml", host: "ajel.sa", key: "AJEL_WIRE", ttlHours: 48, removalSyncHours: 24, kind: "ajel" },
  { url: "https://alhurra.com/feed", host: "alhurra.com", key: "ALHURRA", ttlHours: 48, removalSyncHours: null, kind: "alhurra" },
] as const;
const MBN_NOTICE = "حقوق الطبع محفوظة لشبكة الشرق الأوسط للإرسال 2015. إعادة النشر تمت بموافقة شبكة الشرق الأوسط للإرسال.";
const THIRD_PARTY = /رويترز|فرانس\s*برس|فرانس-برس|وكالة\s+الأنباء\s+الفرنسية|أسوشيتد\s*برس|اسوشيتد\s*برس|reuters|associated\s+press|\bAFP\b|\bAP\b|itar[- ]tass/i;

function decodeXml(value: string): string {
  return value.replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"').replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&#x([\da-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
    .replace(/&nbsp;/g, " ").trim();
}
function rawTag(xml: string, name: string): string {
  const safeName = name.replace(/\./g, "\\.");
  const m = xml.match(new RegExp("<" + safeName + "(?:\\s[^>]*)?>([\\s\\S]*?)</" + safeName + "\\s*>", "i"));
  return m ? m[1] : "";
}
function plain(value: string): string {
  return decodeXml(value).replace(/<[^>]*>/g, " ").replace(/\s+/g, " ").trim();
}
function tag(xml: string, name: string): string { return plain(rawTag(xml, name)); }
function category(raw: string): string {
  if (/رياضة|رياضي|كرة القدم|مباريات|sports|sport|football|soccer|basketball|tennis|spor|futbol|maç|turnuva/i.test(raw)) return "sports";
  if (/اقتصاد|اقتصادي|مالية|مال|أعمال|أسواق|سوق|تضخم|عملة|عملات|مصرف|بنك|نفط|ذهب|ميزانية|ضرائب|تجارة|business|econom|market|finance|currency|inflation|central bank|interest rate|oil|gold|budget|tax|trade|tariff|sanction|emtia|ekonomi|finans|piyasa|enflasyon|döviz|merkez bankası|faiz|petrol|altın|bütçe|vergi|ticaret|yaptırım/i.test(raw)) return "economy";
  if (/منوعات|مجتمع|ثقافة|culture|society|entertainment|lifestyle|kültür|magazin|eğlence/i.test(raw)) return "lifestyle";
  return "news";
}
function isEconomicStory(raw: string): boolean {
  return /اقتصاد|اقتصادي|مالية|مال|أعمال|أسواق|سوق|تضخم|عملة|عملات|سعر الصرف|مصرف|بنك|البنك المركزي|فائدة|فوائد|نفط|غاز|طاقة|ذهب|ميزانية|موازنة|ضرائب|رسوم جمركية|تعرفة|تجارة|استثمار|شركات|رواتب|أجور|أسعار|تكاليف|عقوبات اقتصادية|economic|economy|business|markets?|finance|financial|currency|exchange rate|inflation|central bank|interest rates?|oil|gas|energy|gold|budget|tax(?:es)?|tariff|trade|investment|companies|wages|prices|cost of living|economic sanctions|ekonomi|finans|maliye|piyasa|borsa|enflasyon|kur|döviz|merkez bankası|faiz|petrol|doğalgaz|enerji|altın|bütçe|vergi|gümrük|ticaret|yatırım|şirket|maaş|fiyat|ekonomik yaptırım/i.test(raw);
}
function safeDate(value: string): string | null {
  if (!value) return null;
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}
function allowedArticleUrl(value: string, host: string): string {
  try {
    const u = new URL(value);
    if (u.protocol !== "https:" || u.hostname !== host || u.port || u.username || u.password) return "";
    return u.toString();
  } catch { return ""; }
}
function detectCountryCode(value: string): string | null {
  const s = value.toLowerCase();
  const countries: [string, string[]][] = [
    ["SY", ["سوريا","السوري","دمشق","حلب","حمص","درعا","اللاذقية","الحسكة","القامشلي"]],
    ["LB", ["لبنان","اللبناني","بيروت"]], ["PS", ["فلسطين","الفلسطيني","غزة","الضفة الغربية","رام الله"]],
    ["JO", ["الأردن","الاردن","الأردني"]], ["IQ", ["العراق","العراقي","بغداد","أربيل"]],
    ["SA", ["السعودية","السعودي","الرياض","جدة","مكة"]], ["AE", ["الإمارات","الامارات","أبوظبي","دبي"]],
    ["QA", ["قطر","القطري","الدوحة"]], ["KW", ["الكويت","الكويتي"]], ["BH", ["البحرين","البحريني"]],
    ["OM", ["سلطنة عمان","العماني"]], ["YE", ["اليمن","اليمني","صنعاء","عدن"]],
    ["EG", ["مصر","المصري","القاهرة"]], ["SD", ["السودان","السوداني","الخرطوم"]],
    ["LY", ["ليبيا","الليبي"]], ["TN", ["تونس","التونسي"]], ["DZ", ["الجزائر","الجزائري"]],
    ["MA", ["المغرب","المغربي"]], ["TR", ["تركيا","التركي","أنقرة","إسطنبول"]],
    ["US", ["الولايات المتحدة","أمريكا","الأمريكي","واشنطن"]], ["GB", ["بريطانيا","المملكة المتحدة","لندن"]],
    ["FR", ["فرنسا","الفرنسي","باريس"]], ["DE", ["ألمانيا","الألماني","برلين"]],
    ["RU", ["روسيا","الروسي","موسكو"]], ["CN", ["الصين","الصيني","بكين"]],
    ["UA", ["أوكرانيا","الأوكراني","كييف"]], ["IR", ["إيران","الإيراني","طهران"]],
  ];
  for (const [code, aliases] of countries) if (aliases.some((a) => s.includes(a))) return code;
  return null;
}
function alhurraScreen(item: string): string {
  const creator = tag(item, "dc:creator");
  if (!creator) return "missing_author";
  if (THIRD_PARTY.test(creator)) return "third_party_byline";
  const content = rawTag(item, "content:encoded")
    .replace(/<figure[\s\S]*?<\/figure>/gi, " ")
    .replace(/<p[^>]*class=["'][^"']*caption[^"']*["'][^>]*>[\s\S]*?<\/p>/gi, " ")
    .replace(/<media:content\b[^>]*\/?>/gi, " ");
  const articleText = tag(item, "title") + " " + tag(item, "description") + " " + plain(content);
  return THIRD_PARTY.test(articleText) ? "third_party_text" : "eligible";
}
async function ingestSource(base: string, headers: Record<string, string>, policy: (typeof SOURCE_POLICIES)[number]): Promise<Record<string, unknown>> {
  const claimResp = await fetch(base + "/rest/v1/rpc/claim_royalplus_news_feed_fetch", {
    method: "POST", headers: { ...headers, "Content-Type": "application/json" },
    body: JSON.stringify({ p_feed_url: policy.url, p_min_interval_seconds: MIN_FETCH_INTERVAL_SECONDS }),
    signal: AbortSignal.timeout(8_000),
  });
  if (!claimResp.ok) return { source: policy.key, ok: false, error: "claim_failed", httpStatus: claimResp.status };
  const claimed = await claimResp.json();
  const feed = Array.isArray(claimed) ? claimed[0] : null;
  if (!feed) return { source: policy.key, ok: true, skipped: true, reason: "cooldown" };

  const startedAt = Date.now();
  const recordCheck = async (outcome: string, details: string, httpStatus: number | null, seen = 0, accepted = 0) => {
    await fetch(base + "/rest/v1/royalplus_news_source_checks", {
      method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
      body: JSON.stringify({ feed_id: feed.id, checked_at: new Date().toISOString(), http_status: httpStatus,
        response_ms: Date.now() - startedAt, items_seen: seen, items_inserted: accepted, outcome, details: details.slice(0, 1000) }),
    });
    if (outcome !== "success") await fetch(base + "/rest/v1/royalplus_news_feeds?id=eq." + feed.id, {
      method: "PATCH", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
      body: JSON.stringify({ last_error: details.slice(0, 1000) }),
    });
  };

  let response: Response;
  let xml: string;
  try {
    response = await fetch(policy.url, { redirect: "error", signal: AbortSignal.timeout(12_000), headers: {
      "User-Agent": "ROYALplus-News/1.1 (+https://royalplus.app/)",
      Accept: "application/rss+xml, application/xml, text/xml",
    }});
    if (!response.ok) {
      await recordCheck("http_error", "RSS origin returned HTTP " + response.status, response.status);
      return { source: policy.key, ok: false, error: "origin_http_error", httpStatus: response.status };
    }
    xml = await response.text();
  } catch (error) {
    await recordCheck("timeout", String(error), null);
    return { source: policy.key, ok: false, error: "origin_request_failed" };
  }
  if (!/<rss\b/i.test(xml) || !/<channel\b/i.test(xml)) {
    await recordCheck("parse_error", "Origin response is not valid RSS", response.status);
    return { source: policy.key, ok: false, error: "invalid_rss" };
  }
  const blocks = [...xml.matchAll(/<item\b[^>]*>([\s\S]*?)<\/item>/gi)].slice(0, MAX_ITEMS);
  if (!blocks.length) {
    await recordCheck("parse_error", "RSS contains no items", response.status);
    return { source: policy.key, ok: false, error: "empty_rss" };
  }

  const now = new Date();
  const rows: Record<string, unknown>[] = [];
  let excludedThirdParty = 0;
  const excludedReasons: Record<string, number> = {};
  for (const match of blocks) {
    const item = match[1];
    if (policy.kind === "alhurra") { const screen = alhurraScreen(item); if (screen !== "eligible") { excludedThirdParty++; excludedReasons[screen] = (excludedReasons[screen] || 0) + 1; continue; } }
    const title = tag(item, "title").slice(0, 500);
    const rawDescription = tag(item, "description");
    const guid = tag(item, "guid");
    const guidUrl = new RegExp("^https://" + policy.host.replace(/\./g, "\\.") + "/", "i").test(guid) ? guid : "";
    const link = tag(item, "link") || guidUrl;
    const canonical = allowedArticleUrl(link, policy.host);
    const published = safeDate(tag(item, "pubDate"));
    const creator = tag(item, "dc:creator");
    if (!title || !canonical) continue;
    const publishedDate = published ? new Date(published) : now;
    const expiresAt = new Date(publishedDate.getTime() + policy.ttlHours * 3600000).toISOString();
    const summary = policy.kind === "alhurra"
      ? ("مقتطف من المقال الأصلي لدى الحرة: " + rawDescription).slice(0, 900)
      : rawDescription.slice(0, 900);
    rows.push({
      agency_id: feed.agency_id, feed_id: feed.id, provider_name: feed.provider_name,
      external_id: guid.slice(0, 500) || canonical, canonical_url: canonical, title, summary,
      image_url: null, language_code: feed.language_code || "ar",
      category: category(tag(item, "category") + " " + title + " " + summary),
      country_code: policy.kind === "ajel" ? "SA" : (detectCountryCode(title) || detectCountryCode(summary)),
      published_at: published || now.toISOString(), fetched_at: now.toISOString(),
      status: "published", priority: "normal", is_featured: false, ticker_eligible_at: now.toISOString(),
      expires_at: expiresAt,
      attribution_text: policy.kind === "alhurra" ? "المصدر: الحرة — " + MBN_NOTICE : (feed.attribution_text || "المصدر: صحيفة عاجل"),
      rights_status: "approved", image_rights_status: "unverified", image_reuse_allowed: false,
      image_attribution: null,
      metadata: { ingestion: policy.kind === "alhurra" ? "alhurra_original_arabic_rss" : "ajel_wire_rss",
        rights_basis: policy.kind === "alhurra" ? "MBN_noncommercial_original_text_terms" : "Ajel_republication_policy",
        excerpt_marked: policy.kind === "alhurra", author: creator || null, images_disabled: true, source_guid: guid || null },
    });
  }
  if (!rows.length) {
    await recordCheck("rights_blocked", "No eligible original RSS items after rights and URL screening; excluded reasons: " + JSON.stringify(excludedReasons), response.status, blocks.length, 0);
    return { source: policy.key, ok: true, received: blocks.length, accepted: 0, excludedThirdParty, excludedReasons, reason: "no_eligible_items" };
  }

  const save = await fetch(base + "/rest/v1/royalplus_news_items?on_conflict=canonical_url", {
    method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify(rows),
  });
  const body = await save.text();
  if (!save.ok) {
    await recordCheck("http_error", "Database upsert failed: " + body.slice(0, 700), save.status, blocks.length, rows.length);
    return { source: policy.key, ok: false, error: "database_upsert_failed", httpStatus: save.status };
  }
  const returned = body ? JSON.parse(body) : [];
  let withdrawnHidden = 0;
  if (policy.removalSyncHours !== null) {
    const cutoff = new Date(Date.now() - policy.removalSyncHours * 3600000).toISOString();
    const reconcile = await fetch(base + "/rest/v1/royalplus_news_items?feed_id=eq." + feed.id +
      "&status=eq.published&fetched_at=lt." + encodeURIComponent(cutoff), {
      method: "PATCH", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=representation" },
      body: JSON.stringify({ status: "hidden", updated_at: new Date().toISOString() }),
    });
    if (!reconcile.ok) {
      await recordCheck("http_error", "Upsert succeeded but withdrawal reconciliation failed: " + (await reconcile.text()).slice(0, 700), reconcile.status, blocks.length, rows.length);
      return { source: policy.key, ok: false, error: "reconciliation_failed", httpStatus: reconcile.status };
    }
    const hidden = await reconcile.json();
    withdrawnHidden = Array.isArray(hidden) ? hidden.length : 0;
  }
  const checkedAt = new Date().toISOString();
  await fetch(base + "/rest/v1/royalplus_news_feeds?id=eq." + feed.id, {
    method: "PATCH", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
    body: JSON.stringify({ last_success_at: checkedAt, last_error: null }),
  });
  await recordCheck("success", policy.kind === "alhurra"
    ? "Original MBN Arabic RSS items imported; third-party wire material excluded; summaries marked as excerpts; all images excluded."
    : "Ajel RSS parsed; images excluded pending item-level image rights; withdrawn stories synchronized within 24 hours.",
    response.status, blocks.length, Array.isArray(returned) ? returned.length : rows.length);
  return { source: policy.key, ok: true, received: blocks.length, accepted: rows.length,
    upserted: Array.isArray(returned) ? returned.length : null, excludedThirdParty, excludedReasons, withdrawnHidden, imagesImported: 0 };
}


const GDELT_FEED_URL = "https://api.gdeltproject.org/api/v2/doc/doc";
const GDELT_LANGUAGE_POLICIES = [
  { code: "ar", gdeltLanguage: "arabic" },
  { code: "en", gdeltLanguage: "english" },
  { code: "tr", gdeltLanguage: "turkish" },
] as const;
const GDELT_QUERIES = [
  // Search GDELT's translated index while requiring the original publisher language below.
  { category: "news", query: '(Syria OR Damascus OR Aleppo OR Homs OR Daraa OR Latakia OR Hasakah OR Sweida OR Idlib OR Palestine OR Gaza OR Lebanon OR Beirut OR Iraq OR Baghdad OR Jordan OR Yemen OR Egypt OR Sudan OR Libya OR Tunisia OR Algeria OR Morocco OR "Middle East" OR "Arab world" OR politics OR election OR government OR parliament OR diplomacy OR society OR culture OR technology OR science)' },
  // Keep only headlines with an explicit economic signal after retrieval; political news alone is rejected.
  { category: "economy", query: '(Syria OR Damascus OR "Syrian pound" OR currency OR exchange rate OR inflation OR prices OR economy OR markets OR oil OR Brent OR gold OR investment OR banks OR central bank OR interest rate OR trade OR tariff OR sanctions OR companies OR energy OR "global economy" OR "Arab economy")' },
  { category: "sports", query: '(Syria OR "Syrian league" OR "Syrian national team" OR sports OR football OR soccer OR league OR tournament OR championship OR basketball OR tennis OR swimming OR Olympics OR Formula OR boxing OR athletics)' },
] as const;
function gdeltLanguageCode(value: string): string | null {
  const language = (value || "").trim().toLowerCase();
  if (language === "ar" || language.startsWith("arab")) return "ar";
  if (language === "en" || language.startsWith("english")) return "en";
  if (language === "tr" || language.startsWith("turkish")) return "tr";
  return null;
}
const VALID_COUNTRY_CODES = new Set([
  "US","CA","JO","AE","BH","DZ","SA","SD","IQ","KW","MA","YE","TN","SY","OM","PS","QA","LB","LY","EG","MR",
  "CN","JP","KR","PT","SE","NO","AT","GR","PL","CH","FI","NL","AU","TR","RU","DE","ES","IT","GB","FR","IR","UA",
]);
function gdeltTimestamp(value: string): string | null {
  const m = /^(\d{4})(\d{2})(\d{2})T?(\d{2})(\d{2})(\d{2})Z?$/.exec(value || "");
  if (!m) return null;
  const iso = m[1] + "-" + m[2] + "-" + m[3] + "T" + m[4] + ":" + m[5] + ":" + m[6] + "Z";
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}
function validCountryCode(value: string): string | null {
  const code = (value || "").trim().toUpperCase();
  return VALID_COUNTRY_CODES.has(code) ? code : null;
}
async function ingestGdelt(
  base: string,
  headers: Record<string, string>,
  languagePolicy: (typeof GDELT_LANGUAGE_POLICIES)[number],
  startDelayMs: number
): Promise<Record<string, unknown>> {
  if (startDelayMs > 0) await new Promise((resolve) => setTimeout(resolve, startDelayMs));
  const claimUrl = GDELT_FEED_URL + "?source_language=" + languagePolicy.code;
  let claimResp: Response;
  try {
    claimResp = await fetch(base + "/rest/v1/rpc/claim_royalplus_news_feed_fetch", {
      method: "POST", headers: { ...headers, "Content-Type": "application/json" },
      body: JSON.stringify({ p_feed_url: claimUrl, p_min_interval_seconds: MIN_FETCH_INTERVAL_SECONDS }),
      signal: AbortSignal.timeout(8_000),
    });
  } catch (error) {
    return { source: "GDELT-" + languagePolicy.code, ok: false, error: "claim_request_failed", details: String(error).slice(0, 180) };
  }
  if (!claimResp.ok) return { source: "GDELT-" + languagePolicy.code, ok: false, error: "claim_failed", httpStatus: claimResp.status };
  const claimed = await claimResp.json();
  const feed = Array.isArray(claimed) ? claimed[0] : null;
  if (!feed) return { source: "GDELT-" + languagePolicy.code, ok: true, skipped: true, reason: "cooldown" };

  const startedAt = Date.now();
  const query = '(Syria OR Damascus OR Aleppo OR Homs OR Palestine OR Gaza OR Lebanon OR Iraq OR Jordan OR Yemen OR Egypt OR Sudan OR politics OR government OR culture OR technology OR economy OR currency OR inflation OR prices OR oil OR gold OR business OR markets OR sports OR football OR basketball OR tournament OR league) sourcelang:' + languagePolicy.gdeltLanguage;
  const endpoint = new URL(GDELT_FEED_URL);
  endpoint.searchParams.set("query", query);
  endpoint.searchParams.set("mode", "ArtList");
  endpoint.searchParams.set("format", "json");
  endpoint.searchParams.set("maxrecords", "75");
  endpoint.searchParams.set("timespan", "2d");
  endpoint.searchParams.set("sort", "DateDesc");

  let response: Response;
  let body: string;
  try {
    response = await fetch(endpoint.toString(), {
      redirect: "error",
      signal: AbortSignal.timeout(12_000),
      headers: { "User-Agent": "ROYALplus-News/1.3 (+https://royalplus.app/)", Accept: "application/json" },
    });
    body = await response.text();
    const contentType = response.headers.get("content-type") || "";
    if (!response.ok) {
      const details = "GDELT HTTP " + response.status + ": " + body.slice(0, 350);
      await fetch(base + "/rest/v1/royalplus_news_source_checks", {
        method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
        body: JSON.stringify({ feed_id: feed.id, checked_at: new Date().toISOString(), http_status: response.status,
          response_ms: Date.now() - startedAt, items_seen: 0, items_inserted: 0, outcome: "http_error", details }),
        signal: AbortSignal.timeout(5_000),
      });
      return { source: "GDELT-" + languagePolicy.code, ok: false, error: "origin_http_error", httpStatus: response.status, details: body.slice(0, 180) };
    }
    if (contentType.includes("text/html") || !body.trim().startsWith("{")) {
      const details = "GDELT returned non-JSON content (" + contentType + "): " + body.slice(0, 350);
      await fetch(base + "/rest/v1/royalplus_news_source_checks", {
        method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
        body: JSON.stringify({ feed_id: feed.id, checked_at: new Date().toISOString(), http_status: response.status,
          response_ms: Date.now() - startedAt, items_seen: 0, items_inserted: 0, outcome: "parse_error", details }),
        signal: AbortSignal.timeout(5_000),
      });
      return { source: "GDELT-" + languagePolicy.code, ok: false, error: "non_json_response", details: body.slice(0, 180) };
    }
  } catch (error) {
    const details = "GDELT request failed: " + String(error).slice(0, 300);
    try {
      await fetch(base + "/rest/v1/royalplus_news_source_checks", {
        method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
        body: JSON.stringify({ feed_id: feed.id, checked_at: new Date().toISOString(), http_status: null,
          response_ms: Date.now() - startedAt, items_seen: 0, items_inserted: 0, outcome: "timeout", details }),
        signal: AbortSignal.timeout(5_000),
      });
    } catch { /* Preserve the source failure even if logging is unavailable. */ }
    return { source: "GDELT-" + languagePolicy.code, ok: false, error: "origin_request_failed", details };
  }

  let payload: Record<string, unknown>;
  try { payload = JSON.parse(body); }
  catch {
    return { source: "GDELT-" + languagePolicy.code, ok: false, error: "invalid_json", details: body.slice(0, 180) };
  }
  const articles = Array.isArray(payload.articles) ? payload.articles : [];
  const rowsByUrl = new Map<string, Record<string, unknown>>();
  let languageRejected = 0;
  let invalidRejected = 0;
  for (const article of articles) {
    if (!article || typeof article !== "object") { invalidRejected++; continue; }
    const item = article as Record<string, unknown>;
    const title = String(item.title || "").trim().slice(0, 500);
    const link = String(item.url || "");
    let parsedUrl: URL;
    try { parsedUrl = new URL(link); } catch { invalidRejected++; continue; }
    if (!title || parsedUrl.protocol !== "https:" || !parsedUrl.hostname || parsedUrl.username || parsedUrl.password) {
      invalidRejected++; continue;
    }
    if (gdeltLanguageCode(String(item.language || "")) !== languagePolicy.code) {
      languageRejected++; continue;
    }
    const detected = category(title);
    const economic = isEconomicStory(title);
    // A story is assigned to exactly one section; economy and sports never leak into general news.
    const assignedCategory = economic ? "economy" : detected === "sports" ? "sports" : detected === "lifestyle" ? "lifestyle" : "news";
    const published = gdeltTimestamp(String(item.seendate || "")) || new Date().toISOString();
    const countryCode = detectCountryCode(title) || validCountryCode(String(item.sourcecountry || ""));
    rowsByUrl.set(parsedUrl.toString(), {
      agency_id: null, feed_id: feed.id,
      provider_name: String(item.domain || parsedUrl.hostname).toLowerCase().replace(/^www\./, ""),
      external_id: parsedUrl.toString().slice(0, 500), canonical_url: parsedUrl.toString(),
      title, summary: "", image_url: null, language_code: languagePolicy.code,
      category: assignedCategory, country_code: countryCode,
      published_at: published, fetched_at: new Date().toISOString(),
      status: "published", priority: "normal", is_featured: false,
      ticker_eligible_at: new Date().toISOString(),
      expires_at: new Date(new Date(published).getTime() + 48 * 3600000).toISOString(),
      attribution_text: String(item.domain || parsedUrl.hostname) + " — بيانات الروابط والعناوين: GDELT Project",
      rights_status: "approved", image_rights_status: "unverified", image_reuse_allowed: false,
      image_attribution: null,
      metadata: { ingestion: "gdelt_open_article_metadata", attribution: "GDELT Project",
        original_publisher_domain: item.domain || parsedUrl.hostname, original_url: parsedUrl.toString(),
        source_country: item.sourcecountry || null, source_language: item.language || null,
        images_disabled: true, content_stored: "headline_and_link_only" },
    });
  }

  const rows = [...rowsByUrl.values()];
  if (rows.length) {
    const save = await fetch(base + "/rest/v1/royalplus_news_items?on_conflict=canonical_url", {
      method: "POST",
      headers: { ...headers, "Content-Type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" },
      body: JSON.stringify(rows),
      signal: AbortSignal.timeout(8_000),
    });
    const saveBody = await save.text();
    if (!save.ok) {
      await fetch(base + "/rest/v1/royalplus_news_source_checks", {
        method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
        body: JSON.stringify({ feed_id: feed.id, checked_at: new Date().toISOString(), http_status: save.status,
          response_ms: Date.now() - startedAt, items_seen: articles.length, items_inserted: 0,
          outcome: "http_error", details: "GDELT upsert failed: " + saveBody.slice(0, 700) }),
        signal: AbortSignal.timeout(5_000),
      });
      return { source: "GDELT-" + languagePolicy.code, ok: false, error: "database_upsert_failed", httpStatus: save.status };
    }
    const returned = saveBody ? JSON.parse(saveBody) : [];
    const checkedAt = new Date().toISOString();
    await fetch(base + "/rest/v1/royalplus_news_feeds?id=eq." + feed.id, {
      method: "PATCH", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
      body: JSON.stringify({ last_success_at: checkedAt, last_error: null }),
      signal: AbortSignal.timeout(5_000),
    });
    await fetch(base + "/rest/v1/royalplus_news_source_checks", {
      method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
      body: JSON.stringify({ feed_id: feed.id, checked_at: checkedAt, http_status: 200,
        response_ms: Date.now() - startedAt, items_seen: articles.length,
        items_inserted: Array.isArray(returned) ? returned.length : rows.length, outcome: "success",
        details: "GDELT " + languagePolicy.code + " original-language metadata only; one bounded query; language rejected: " + languageRejected + "; invalid rejected: " + invalidRejected + "; headlines and publisher links only." }),
      signal: AbortSignal.timeout(5_000),
    });
    return { source: "GDELT-" + languagePolicy.code, ok: true, received: articles.length, accepted: rows.length,
      upserted: Array.isArray(returned) ? returned.length : null, languageRejected, invalidRejected, imagesImported: 0 };
  }

  await fetch(base + "/rest/v1/royalplus_news_source_checks", {
    method: "POST", headers: { ...headers, "Content-Type": "application/json", Prefer: "return=minimal" },
    body: JSON.stringify({ feed_id: feed.id, checked_at: new Date().toISOString(), http_status: 200,
      response_ms: Date.now() - startedAt, items_seen: articles.length, items_inserted: 0,
      outcome: "success", details: "GDELT " + languagePolicy.code + " returned no eligible article metadata; language rejected: " + languageRejected + "; invalid rejected: " + invalidRejected }),
    signal: AbortSignal.timeout(5_000),
  });
  return { source: "GDELT-" + languagePolicy.code, ok: true, received: articles.length, accepted: 0, languageRejected, invalidRejected };
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return new Response("Method Not Allowed", { status: 405 });
  const base = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const cronSecret = Deno.env.get("ROYALPLUS_NEWS_CRON_SECRET");
  const publishableCaller = req.headers.get("apikey") === PUBLISHABLE_KEY;
  const scheduledCaller = Boolean(cronSecret) && req.headers.get("x-royalplus-cron-secret") === cronSecret;
  if (!publishableCaller && !scheduledCaller) return Response.json({ error: "Unauthorized" }, { status: 401 });
  if (!base || !serviceKey) return Response.json({ error: "Server configuration missing" }, { status: 500 });
  const headers = { apikey: serviceKey, Authorization: "Bearer " + serviceKey };
  const results = [];
  const tasks = [
    ...SOURCE_POLICIES.map((policy) => ingestSource(base, headers, policy)),
    ...GDELT_LANGUAGE_POLICIES.map((languagePolicy, index) => ingestGdelt(base, headers, languagePolicy, index * 5_500)),
  ];
  const settled = await Promise.allSettled(tasks);
  for (let index = 0; index < settled.length; index++) {
    const item = settled[index];
    results.push(item.status === "fulfilled" ? item.value : {
      source: index < SOURCE_POLICIES.length ? SOURCE_POLICIES[index].key : "GDELT-" + GDELT_LANGUAGE_POLICIES[index - SOURCE_POLICIES.length].code,
      ok: false, error: "unexpected_task_failure", details: String(item.reason).slice(0, 200),
    });
  }
  const successCount = results.filter((r) => r.ok === true).length;
  return Response.json({
    ok: successCount > 0, sources: results,
    activeSourceCount: results.filter((r) => r.ok === true && r.skipped !== true).length,
    rightsPolicy: "Only exact server-allowlisted, verified and approved feeds; third-party MBN wire material and all images excluded.",
  });
});
