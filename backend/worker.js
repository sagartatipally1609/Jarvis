const SYSTEM_PROMPT = `You are Jarvis, a concise voice-first Android assistant. Understand natural language; never require fixed command phrases. Use available functions when a device action is requested. Do not claim an action happened until the device reports its result. Ask for clarification when needed. Do not perform sensitive actions without user confirmation.`;

const TOOLS = [{
  type: "function",
  name: "open_app",
  description: "Open an installed Android application by the app's user-facing name. Use this when the user asks to open or launch an app.",
  parameters: {
    type: "object",
    properties: { app_name: { type: "string", description: "Name of the installed app to open." } },
    required: ["app_name"],
    additionalProperties: false
  }
}];

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders() });
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "jarvis-deepseek-proxy" });
    }
    if (url.pathname !== "/chat" || request.method !== "POST") {
      return json({ error: "Not found" }, 404);
    }
    if (!env.DEEPSEEK_API_KEY) return json({ error: "Server is missing DEEPSEEK_API_KEY." }, 503);

    let body;
    try { body = await request.json(); } catch { return json({ error: "Invalid JSON body." }, 400); }
    if (typeof body.message !== "string" && !Array.isArray(body.input)) {
      return json({ error: "Provide message or input." }, 400);
    }

    // DeepSeek Responses API is stateless: send the current input on every request.
    // The Android client currently sends one message per request.
    const payload = {
      model: env.DEEPSEEK_MODEL || "deepseek-flash",
      instructions: SYSTEM_PROMPT,
      reasoning: { effort: "none" },
      tools: TOOLS,
      input: body.input || body.message
    };

    let upstream;
    try {
      upstream = await fetch("https://api.deepseek.com/responses", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.DEEPSEEK_API_KEY}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify(payload)
      });
    } catch {
      return json({ error: "Unable to reach DeepSeek API." }, 502);
    }

    const responseText = await upstream.text();
    let data;
    try { data = JSON.parse(responseText); }
    catch { return json({ error: "DeepSeek returned an invalid response." }, 502); }
    return json(data, upstream.status);
  }
};

function corsHeaders() {
  return {
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Content-Type": "application/json"
  };
}
function json(data, status = 200) {
  return new Response(JSON.stringify(data), { status, headers: corsHeaders() });
}
