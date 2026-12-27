# Jarvis DeepSeek backend

This Cloudflare Worker proxies requests to the DeepSeek Responses API. The DeepSeek API key is stored as a Cloudflare Worker secret and is never included in the Android APK or repository.

## One-time setup

1. Create or select the existing Jarvis Cloudflare Worker.
2. In Cloudflare Workers & Pages → your Jarvis Worker → Settings → Variables and Secrets, add a secret named `DEEPSEEK_API_KEY` containing your DeepSeek API key.
3. Set the Worker variable `DEEPSEEK_MODEL` to `deepseek-flash` (optional; this is the default).
4. In GitHub repository Settings → Secrets and variables → Actions, keep:
   - `CLOUDFLARE_API_TOKEN`: a Cloudflare API token permitted to deploy Workers.
   - `CLOUDFLARE_ACCOUNT_ID`: your Cloudflare account ID.
5. Deploy the backend using the “Deploy Jarvis DeepSeek backend” workflow after the DeepSeek secret is configured.
6. Test your Worker URL at `/health`. It should return `{"ok":true,"service":"jarvis-deepseek-proxy"}`.

## API

- `GET /health` — health check.
- `POST /chat` — accepts `{"message":"Hello Jarvis"}` or `{"input":[...]}`.
- The Worker returns the DeepSeek Responses API response in its native Responses-compatible format. The Android client reads `output[].content[].text` where the content type is `output_text`.

## Conversation context

The DeepSeek Responses API is stateless. The current Android client sends one message per request, so each request is independent. To add multi-turn conversation memory later, the client/backend must store and resend the prior message history in `input`; do not rely on OpenAI's `previous_response_id` or server-side response storage.

## Security

Never commit API keys. Store `DEEPSEEK_API_KEY` only as a Cloudflare Worker secret. Rotate a key immediately if it is exposed. Restrict the Cloudflare deployment token to the minimum Workers deployment permissions. DeepSeek API usage is billed separately from Cloudflare hosting.
