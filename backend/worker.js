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
  },
  strict: true
}];

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { headers: corsHeaders() });
    if (url.pathname === "/health" && request.method === "GET") {
      return json({ ok: true, service: "jarvis-openai-proxy" });
    }
    if (url.pathname !== "/chat" || request.method !== "POST") {
      return json({ error: "Not found" }, 404);
    }
    if (!env.OPENAI_API_KEY) return json({ error: "Server is missing OPENAI_API_KEY." }, 503);
    let body;
    try { body = await request.json(); } catch { return json({ error: "Invalid JSON body." }, 400); }
    if (typeof body.message !== "string" && !Array.isArray(body.input)) {
      return json({ error: "Provide message or input." }, 400);
    }

    const payload = {
      model: env.OPENAI_MODEL || "gpt-4.1-mini",
      instructions: SYSTEM_PROMPT,
      tools: TOOLS,
      input: body.input || body.message,
      store: true
    };
    if (body.previous_response_id) payload.previous_response_id = body.previous_response_id;

    const upstream = await fetch("https://api.openai.com/v1/responses", {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${env.OPENAI_API_KEY}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify(payload)
    });
    const data = await upstream.json();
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
