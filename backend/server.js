import crypto from "node:crypto";
import express from "express";

const app = express();
app.use(express.json({ limit: "64kb" }));

const BOT_TOKEN = process.env.TELEGRAM_BOT_TOKEN || "";
const WEBHOOK_SECRET = process.env.TELEGRAM_WEBHOOK_SECRET || "";
const AUTHORIZED_CHAT_IDS = new Set(
  (process.env.AUTHORIZED_CHAT_IDS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean)
);
const ALLOWED_COMMANDS = new Set([
  "/status",
  "/connection",
  "/share_start",
  "/share_stop",
  "/disconnect",
  "/help",
]);

// Simple per-chat rate limiter (20 requests/min)
const rateBuckets = new Map();
function isRateLimited(chatId) {
  const now = Date.now();
  const bucket = (rateBuckets.get(chatId) || []).filter((t) => now - t < 60_000);
  if (bucket.length >= 20) return true;
  bucket.push(now);
  rateBuckets.set(chatId, bucket);
  return false;
}

function verifySecretToken(provided, expected) {
  if (!expected || !provided) return false;
  const a = Buffer.from(provided, "utf8");
  const b = Buffer.from(expected, "utf8");
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

async function sendTelegramReply(chatId, text) {
  if (!BOT_TOKEN) return;
  const url = `https://api.telegram.org/bot${BOT_TOKEN}/sendMessage`;
  await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      chat_id: chatId,
      text: String(text).slice(0, 4000),
    }),
  });
}

// In-memory audit queue (replace with Firestore Admin SDK in production deployment)
const recentAuditEvents = [];

app.get("/health", (_req, res) => {
  res.json({ status: "ok", configured: Boolean(BOT_TOKEN && WEBHOOK_SECRET) });
});

app.post("/telegram/webhook", async (req, res) => {
  const secretHeader = req.get("X-Telegram-Bot-Api-Secret-Token") || "";
  if (!verifySecretToken(secretHeader, WEBHOOK_SECRET)) {
    return res.status(401).json({ error: "Unauthorized webhook signature" });
  }

  const msg = req.body?.message;
  const chatId = msg?.chat?.id != null ? String(msg.chat.id) : "";
  const rawText = typeof msg?.text === "string" ? msg.text.trim() : "";
  if (!chatId || !rawText) {
    return res.status(200).json({ ok: true });
  }

  if (!AUTHORIZED_CHAT_IDS.has(chatId)) {
    recentAuditEvents.unshift({
      eventType: "SECURITY",
      severity: "ALERT",
      chatId,
      summary: "Rejected command from unauthorized Telegram chat ID",
      timestamp: new Date().toISOString(),
    });
    recentAuditEvents.splice(100);
    return res.status(200).json({ ok: true, rejected: true });
  }

  if (isRateLimited(chatId)) {
    await sendTelegramReply(chatId, "Rate limit exceeded. Try again in a moment.");
    return res.status(429).json({ error: "Too many requests" });
  }

  const cmd = rawText.split(/\s+/)[0].toLowerCase().split("@")[0];
  if (!ALLOWED_COMMANDS.has(cmd)) {
    await sendTelegramReply(
      chatId,
      "Unknown command. Available: /status /connection /share_start /share_stop /disconnect /help"
    );
    return res.status(200).json({ ok: true });
  }

  recentAuditEvents.unshift({
    eventType: "TELEGRAM_BOT",
    severity: "INFO",
    chatId,
    command: cmd,
    timestamp: new Date().toISOString(),
  });
  recentAuditEvents.splice(100);

  if (cmd === "/help") {
    await sendTelegramReply(
      chatId,
      "XVIDEO APP Authorized Commands:\n/status — Device battery, network & permissions\n/connection — Active pairing & encryption status\n/share_start — Request screen share (requires owner consent)\n/share_stop — Stop active screen share immediately\n/disconnect — Revoke active remote session"
    );
  } else {
    await sendTelegramReply(
      chatId,
      `Command ${cmd} verified and queued for your authorized XVIDEO APP device.`
    );
  }

  return res.status(200).json({ ok: true, command: cmd });
});

app.get("/api/audit", (req, res) => {
  const authHeader = req.get("Authorization") || "";
  const expectedBearer = `Bearer ${WEBHOOK_SECRET}`;
  if (!verifySecretToken(authHeader, expectedBearer)) {
    return res.status(401).json({ error: "Unauthorized" });
  }
  res.json({ events: recentAuditEvents });
});

const port = Number(process.env.PORT || 8443);
app.listen(port, () => {
  console.log(`XVIDEO APP Telegram webhook API listening on port ${port}`);
});
