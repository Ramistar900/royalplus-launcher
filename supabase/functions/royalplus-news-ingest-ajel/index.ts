import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const FEED_URL = "https://ajel.sa/rss.xml";
const PUBLISHABLE_KEY = "sb_publishable_rltTQCQ_SlGkj_eRecMVaQ_gu-Sw_bW";
const ATTRIBUTION = "المصدر: صحيفة عاجل";
const MAX_ITEMS = 60;
const ITEM_TTL_HOURS = 48;
const MIN_FETCH_INTERVAL_SECONDS = 600;

function decodeXml(value: string): string {
  return value
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"').replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(Number(n)))
    .replace(/&#x([\da-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
    .trim();
}
function tag(xml: string, name: string): string {
  const m = xml.match(new RegExp("<" + name + "(?:\\s[^>]*)?>([\\s\\S]*?)</" + name + ">", "i"));
  return m ? decodeXml(m[1].replace(/<[^>]+>/g, " ").replace(/\s+/g, " ")) : "";
}
function category(raw: string): string {
  const s = raw.trim();
  if (/رياضة|sports/i.test(s)) return "sports";
  if (/اقتصاد|econom/i.test(s)) return "economy";
  if (/منوعات|مجتمع|ثقافة|culture|society|entertainment/i.test(s)) return "lifestyle";
  return "news";
}
// Infer the story's country from its headline/summary, not from the publisher's country.
function detectCountryCode(text: string): string | null {
  const s = text.toLocaleLowerCase("ar");
  const countries: Array<[string, string[]]> = [
    ["SY", ["سوريا", "سورية", "السوري", "السورية", "دمشق", "حلب", "حمص", "اللاذقية", "درعا", "الحسكة", "إدلب", "طرطوس", "القامشلي"]],
    ["PS", ["فلسطين", "الفلسطيني", "الفلسطينية", "غزة", "الضفة الغربية", "القدس"]],
    ["LB", ["لبنان", "اللبناني", "بيروت"]], ["JO", ["الأردن", "الاردن", "الأردني"]],
    ["IQ", ["العراق", "العراقي", "بغداد", "أربيل"]], ["SA", ["السعودية", "السعودي", "الرياض", "جدة", "مكة"]],
    ["AE", ["الإمارات", "الامارات", "الإماراتي", "أبوظبي", "دبي"]], ["QA", ["قطر", "القطري", "الدوحة"]],
    ["KW", ["الكويت", "الكويتي"]], ["BH", ["البحرين", "البحريني"]], ["OM", ["سلطنة عمان", "العماني"]],
    ["YE", ["اليمن", "اليمني", "صنعاء", "عدن"]], ["EG", ["مصر", "المصري", "القاهرة", "الإسكندرية"]],
    ["SD", ["السودان", "السوداني", "الخرطوم"]], ["LY", ["ليبيا", "الليبي"]], ["TN", ["تونس", "التونسي"]],
    ["DZ", ["الجزائر", "الجزائري"]], ["MA", ["المغرب", "المغربي"]], ["MR", ["موريتانيا", "الموريتاني"]],
    ["SO", ["الصومال", "الصومالي"]], ["TR", ["تركيا", "التركي", "أنقرة", "إسطنبول"]],
    ["US", ["الولايات المتحدة", "أمريكا", "الأمريكي", "واشنطن"]], ["GB", ["بريطانيا", "المملكة المتحدة", "البريطاني", "لندن"]],
    ["FR", ["فرنسا", "الفرنسي", "باريس"]], ["DE", ["ألمانيا", "الألماني", "برلين"]],
    ["RU", ["روسيا", "الروسي", "موسكو"]], ["CN", ["الصين", "الصيني", "بكين"]],
    ["UA", ["أوكرانيا", "الأوكراني", "كييف"]], ["IR", ["إيران", "الإيراني", "طهران"]],
    ["IL", ["إسرائيل", "الإسرائيلي", "تل أبيب"]]
  ];
  for (const [code, aliases] of countries) {
    if (aliases.some((alias) => s.includes(alias))) return code;
  }
  return null;
}

function safeDate(value: string): string | null {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return new Response("Method Not Allowed", { status: 405 });
  // This endpoint can be called by the public app, but it accepts no caller-supplied URL,
  // article content, or database operation. The only action is a fixed Ajel RSS refresh.
  if (req.headers.get("apikey") !== PUBLISHABLE_KEY) {
    return Response.json({ error: "Unauthorized" }, { status: 401 });
  }

  const base = Deno.env.get("SUPABASE_URL")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  if (!base || !serviceKey) return Response.json({ error: "Server configuration missing" }, { status: 500 });
  const headers = { apikey: serviceKey, Authorization: "Bearer " + serviceKey };

  // Atomic database claim prevents public callers from fetching the upstream feed more than
  // once every 10 minutes, even when several devices open the screen simultaneously.
  const claimResp = await fetch(base + "/rest/v1/rpc/claim_royalplus_news_feed_fetch", {
    method: "POST",
    headers: { ...headers, "Content-Type": "application/json" },
    body: JSON.stringify({ p_feed_url: FEED_URL, p_min_interval_seconds: MIN_FETCH_INTERVAL_SECONDS }),
  });
  if (!claimResp.ok) return Response.json({ error: "Could not claim source refresh" }, { status: 502 });
  const claimed = await claimResp.json();
  const feed = Array.isArray(claimed) ? claimed[0] : null;
  if (!feed) return Response.json({ ok: true, skipped: true, reason: "source refresh cooldown" });

  const startedAt = Date.now();
  const recordCheck = async (outcome: string, details: string, httpStatus: number | null, seen = 0, accepted = 0) => {
    const checkedAt = new Date().toISOString();
    await fetch(base + "/rest/v1/royalplus_news_source_checks", {
      method: "POST",
      headers: { ...headers, "Content-Type": "application/json", "Prefer": "return=minimal" },
      body: JSON.stringify({
        feed_id: feed.id,
        checked_at: checkedAt,
        http_status: httpStatus,
        response_ms: Date.now() - startedAt,
        items_seen: seen,
        items_inserted: accepted,
        outcome,
        details: details.slice(0, 1000),
      }),
    });
    if (outcome !== "success") {
      await fetch(base + "/rest/v1/royalplus_news_feeds?id=eq." + feed.id, {
        method: "PATCH",
        headers: { ...headers, "Content-Type": "application/json", "Prefer": "return=minimal" },
        body: JSON.stringify({ last_error: details.slice(0, 1000) }),
      });
    }
  };

  let rssResp: Response;
  let xml: string;
  try {
    rssResp = await fetch(FEED_URL, {
      headers: {
        "User-Agent": "ROYALplus-News/1.0 (+https://ajel.sa/)",
        "Accept": "application/rss+xml, application/xml, text/xml",
      },
    });
    if (!rssResp.ok) {
      await recordCheck("http_error", "RSS origin returned HTTP " + rssResp.status, rssResp.status);
      return Response.json({ error: "RSS origin returned HTTP " + rssResp.status }, { status: 502 });
    }
    xml = await rssResp.text();
  } catch (error) {
    await recordCheck("timeout", String(error), null);
    return Response.json({ error: "RSS origin request failed" }, { status: 502 });
  }

  if (!/<rss\b/i.test(xml) || !/<channel\b/i.test(xml)) {
    await recordCheck("parse_error", "Origin response is not valid RSS", rssResp.status);
    return Response.json({ error: "Origin response is not valid RSS" }, { status: 502 });
  }

  const blocks = [...xml.matchAll(/<item\b[^>]*>([\s\S]*?)<\/item>/gi)].slice(0, MAX_ITEMS);
  if (!blocks.length) {
    await recordCheck("parse_error", "RSS contains no items", rssResp.status);
    return Response.json({ error: "RSS contains no items" }, { status: 502 });
  }

  const now = new Date();
  const rows = [];
  for (const match of blocks) {
    const item = match[1];
    const title = tag(item, "title").slice(0, 500);
    const summary = tag(item, "description").slice(0, 900);
    const guid = tag(item, "guid");
    const link = tag(item, "link") || (/^https:\/\/ajel\.sa\//i.test(guid) ? guid : "");
    const canonical = link.startsWith("https://ajel.sa/") ? link : "";
    const published = safeDate(tag(item, "pubDate"));
    if (!title || !canonical) continue;

    const publishedDate = published ? new Date(published) : now;
    const expiresAt = new Date(publishedDate.getTime() + ITEM_TTL_HOURS * 60 * 60 * 1000).toISOString();
    rows.push({
      agency_id: feed.agency_id,
      feed_id: feed.id,
      provider_name: feed.provider_name,
      external_id: guid.slice(0, 500) || canonical,
      canonical_url: canonical,
      title,
      summary,
      image_url: null,
      language_code: feed.language_code || "ar",
      category: category(tag(item, "category")),
      country_code: detectCountryCode(title + " " + summary),
      published_at: published || now.toISOString(),
      fetched_at: now.toISOString(),
      status: "published",
      priority: "normal",
      is_featured: false,
      ticker_eligible_at: now.toISOString(),
      expires_at: expiresAt,
      attribution_text: feed.attribution_text || ATTRIBUTION,
      rights_status: "approved",
      image_rights_status: "unverified",
      image_reuse_allowed: false,
      image_attribution: null,
      metadata: {
        ingestion: "ajel_wire_rss",
        image_policy: "images_disabled_until_item_level_permission",
        source_guid: guid || null,
      },
    });
  }
  if (!rows.length) {
    await recordCheck("parse_error", "No valid RSS items after URL validation", rssResp.status, blocks.length);
    return Response.json({ error: "No valid RSS items after validation" }, { status: 502 });
  }

  const save = await fetch(base + "/rest/v1/royalplus_news_items?on_conflict=canonical_url", {
    method: "POST",
    headers: { ...headers, "Content-Type": "application/json", "Prefer": "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify(rows),
  });
  const body = await save.text();
  if (!save.ok) {
    await recordCheck("http_error", "Database upsert failed: " + body.slice(0, 700), save.status, blocks.length, rows.length);
    return Response.json({ error: "Database upsert failed" }, { status: 502 });
  }
  const returned = body ? JSON.parse(body) : [];

  // Ajel's policy requires removed stories to be synchronized within 24 hours.
  // Every currently-present RSS item has fetched_at refreshed by the upsert above.
  const removalCutoff = new Date(Date.now() - 24 * 60 * 60 * 1000).toISOString();
  const reconcileResp = await fetch(
    base + "/rest/v1/royalplus_news_items?feed_id=eq." + feed.id +
      "&status=eq.published&fetched_at=lt." + encodeURIComponent(removalCutoff),
    {
      method: "PATCH",
      headers: { ...headers, "Content-Type": "application/json", "Prefer": "return=representation" },
      body: JSON.stringify({ status: "hidden", updated_at: new Date().toISOString() }),
    },
  );
  if (!reconcileResp.ok) {
    await recordCheck("http_error", "RSS upsert succeeded but withdrawn-item reconciliation failed: " + (await reconcileResp.text()).slice(0, 700), reconcileResp.status, blocks.length, rows.length);
    return Response.json({ error: "Withdrawn-item reconciliation failed" }, { status: 502 });
  }
  const hiddenRows = await reconcileResp.json();
  const withdrawnHidden = Array.isArray(hiddenRows) ? hiddenRows.length : 0;

  const checkedAt = new Date().toISOString();
  await fetch(base + "/rest/v1/royalplus_news_feeds?id=eq." + feed.id, {
    method: "PATCH",
    headers: { ...headers, "Content-Type": "application/json", "Prefer": "return=minimal" },
    body: JSON.stringify({ last_success_at: checkedAt, last_error: null }),
  });
  await recordCheck(
    "success",
    "Ajel RSS parsed; images excluded pending item-level image rights; withdrawn RSS items hidden: " + withdrawnHidden,
    rssResp.status,
    blocks.length,
    Array.isArray(returned) ? returned.length : rows.length,
  );

  return Response.json({
    ok: true,
    source: "Ajel Wire",
    received: blocks.length,
    accepted: rows.length,
    upserted: Array.isArray(returned) ? returned.length : null,
    withdrawnHidden,
    attribution: feed.attribution_text || ATTRIBUTION,
    imagesImported: 0,
    categoryMapping: "news/economy/sports/lifestyle",
    expiryHours: ITEM_TTL_HOURS,
    removalSyncHours: 24,
  });
});
