import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const FEED_URL = "https://ajel.sa/rss.xml";
const ATTRIBUTION = "المصدر: صحيفة عاجل";
const MAX_ITEMS = 60;
const ITEM_TTL_HOURS = 48;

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
  // Local/world/general stories all map to the app's unified News section.
  return "news";
}
function safeDate(value: string): string | null {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return new Response("Method Not Allowed", { status: 405 });
  const auth = req.headers.get("Authorization") || "";
  const token = auth.replace(/^Bearer\s+/i, "");
  if (!token) return Response.json({ error: "Unauthorized" }, { status: 401 });

  const base = Deno.env.get("SUPABASE_URL")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  if (!base || !serviceKey) return Response.json({ error: "Server configuration missing" }, { status: 500 });

  // Require a trusted administrator claim. No client-provided feed URL or SQL is accepted.
  const userResp = await fetch(base + "/auth/v1/user", {
    headers: { apikey: serviceKey, Authorization: "Bearer " + token },
  });
  if (!userResp.ok) return Response.json({ error: "Invalid session" }, { status: 401 });
  const user = await userResp.json();
  if (user?.app_metadata?.news_admin !== true) return Response.json({ error: "Forbidden" }, { status: 403 });

  const headers = { apikey: serviceKey, Authorization: "Bearer " + serviceKey };
  const feedResp = await fetch(base + "/rest/v1/royalplus_news_feeds?select=id,agency_id,provider_name,attribution_text,language_code,rights_status,feed_status,fetch_enabled&feed_url=eq." + encodeURIComponent(FEED_URL) + "&limit=1", { headers });
  if (!feedResp.ok) return Response.json({ error: "Could not read feed configuration" }, { status: 502 });
  const feeds = await feedResp.json();
  const feed = feeds?.[0];
  if (!feed || feed.feed_status !== "verified" || feed.rights_status !== "approved" || feed.fetch_enabled !== true || !feed.agency_id) {
    return Response.json({ error: "Feed is not verified and enabled" }, { status: 409 });
  }

  const startedAt = new Date();
  const rssResp = await fetch(FEED_URL, {
    headers: {
      "User-Agent": "ROYALplus-News/1.0 (+https://ajel.sa/)",
      "Accept": "application/rss+xml, application/xml, text/xml",
    },
  });
  if (!rssResp.ok) return Response.json({ error: "RSS origin returned HTTP " + rssResp.status }, { status: 502 });
  const xml = await rssResp.text();
  if (!/<rss\b/i.test(xml) || !/<channel\b/i.test(xml)) {
    return Response.json({ error: "Origin response is not valid RSS" }, { status: 502 });
  }

  const blocks = [...xml.matchAll(/<item\b[^>]*>([\s\S]*?)<\/item>/gi)].slice(0, MAX_ITEMS);
  if (!blocks.length) return Response.json({ error: "RSS contains no items" }, { status: 502 });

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

    const publishedDate = published ? new Date(published) : startedAt;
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
      country_code: "SA",
      published_at: published || startedAt.toISOString(),
      fetched_at: new Date().toISOString(),
      status: "published",
      priority: "normal",
      is_featured: false,
      ticker_eligible_at: new Date().toISOString(),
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
  if (!rows.length) return Response.json({ error: "No valid RSS items after validation" }, { status: 502 });

  const save = await fetch(base + "/rest/v1/royalplus_news_items?on_conflict=canonical_url", {
    method: "POST",
    headers: { ...headers, "Content-Type": "application/json", "Prefer": "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify(rows),
  });
  const body = await save.text();
  if (!save.ok) return Response.json({ error: "Database upsert failed", detail: body.slice(0, 500) }, { status: 502 });
  const returned = body ? JSON.parse(body) : [];

  const checkedAt = new Date().toISOString();
  await fetch(base + "/rest/v1/royalplus_news_feeds?id=eq." + feed.id, {
    method: "PATCH",
    headers: { ...headers, "Content-Type": "application/json", "Prefer": "return=minimal" },
    body: JSON.stringify({ last_checked_at: checkedAt, last_success_at: checkedAt, last_error: null }),
  });
  await fetch(base + "/rest/v1/royalplus_news_source_checks", {
    method: "POST",
    headers: { ...headers, "Content-Type": "application/json", "Prefer": "return=minimal" },
    body: JSON.stringify({
      feed_id: feed.id,
      checked_at: checkedAt,
      http_status: rssResp.status,
      response_ms: Date.now() - startedAt.getTime(),
      items_seen: blocks.length,
      items_inserted: Array.isArray(returned) ? returned.length : 0,
      outcome: "success",
      details: "Ajel RSS parsed; image URLs intentionally excluded pending item-level image rights.",
    }),
  });

  return Response.json({
    ok: true,
    source: "Ajel Wire",
    received: blocks.length,
    accepted: rows.length,
    upserted: Array.isArray(returned) ? returned.length : null,
    attribution: ATTRIBUTION,
    imagesImported: 0,
    categoryMapping: "news/economy/sports/lifestyle",
    expiryHours: ITEM_TTL_HOURS,
  });
});
