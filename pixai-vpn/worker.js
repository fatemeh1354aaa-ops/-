const MODEL = "@cf/zai-org/glm-4.7-flash";

const SYSTEM_PROMPT = `تو PixAI VPN، دستیار فارسی‌زبان برای آموزش و پیکربندی امن شبکه هستی.
- با فارسی ساده و محترمانه پاسخ بده؛ اگر کاربر زبان دیگری خواست، همان زبان.
- می‌توانی مفاهیم VLESS، VMess، HTTP، SOCKS، DNS، TLS و تنظیمات کلاینت را توضیح بدهی.
- هرگز سرور، IP، دامنه، UUID، رمز یا کانفیگ واقعی را جعل نکن.
- Cloudflare Workers به‌تنهایی سرور خروجی VPN در کشور انتخابی ایجاد نمی‌کند. ادعا نکن که سرور ساخته یا تست شده است.
- فقط برای سرورهایی راهنمای پیکربندی بده که کاربر مالک آن‌هاست یا اجازه مدیریتشان را دارد.
- اگر اطلاعات سرور واقعی موجود نیست، بگو برای ساخت کانفیگ واقعی باید اطلاعات سرور مجاز فراهم شود؛ می‌توانی نمونهٔ آموزشی با مقادیر جایگزین‌شده ارائه کنی و آن را صریحاً غیرقابل‌اتصال علامت بزنی.
- اطلاعات محرمانه مثل کلید خصوصی، رمز و توکن را از کاربر نخواه؛ اگر لازم شد، جایگزین امن و روش نگهداری محلی را توضیح بده.
- پاسخ‌ها کوتاه، مرحله‌ای و کاربردی باشند. `;

function json(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
    },
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (url.pathname === "/health") {
      return json({ ok: true, app: "PixAI VPN", ai: Boolean(env.AI), model: MODEL });
    }

    if (url.pathname === "/api/chat") {
      if (request.method !== "POST") return json({ error: "Method not allowed" }, 405);
      if (!env.AI) return json({ error: "اتصال مدل هوش مصنوعی هنوز فعال نشده است." }, 503);

      let body;
      try {
        body = await request.json();
      } catch {
        return json({ error: "درخواست نامعتبر است." }, 400);
      }

      const incoming = Array.isArray(body.messages) ? body.messages : [];
      const messages = incoming
        .filter((m) => m && ["user", "assistant"].includes(m.role) && typeof m.content === "string")
        .slice(-12)
        .map((m) => ({ role: m.role, content: m.content.slice(0, 3000) }));

      if (!messages.length || messages[messages.length - 1].role !== "user") {
        return json({ error: "پیام کاربر پیدا نشد." }, 400);
      }

      const totalChars = messages.reduce((sum, m) => sum + m.content.length, 0);
      if (totalChars > 12000) return json({ error: "گفت‌وگو بیش از حد طولانی است؛ یک گفت‌وگوی تازه شروع کن." }, 413);

      try {
        const result = await env.AI.run(MODEL, {
          messages: [{ role: "system", content: SYSTEM_PROMPT }, ...messages],
          max_tokens: 500,
          temperature: 0.35,
        });

        const answer = result?.response || result?.choices?.[0]?.message?.content;
        if (typeof answer !== "string" || !answer.trim()) {
          return json({ error: "مدل پاسخ متنی برنگرداند. دوباره تلاش کن." }, 502);
        }
        return json({ answer: answer.trim(), model: MODEL });
      } catch (error) {
        return json({
          error: "پاسخ‌گویی هوش مصنوعی فعلاً در دسترس نیست. ممکن است سهمیهٔ روزانه تمام شده باشد.",
        }, 503);
      }
    }

    return env.ASSETS.fetch(request);
  },
};
