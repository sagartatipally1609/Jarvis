# Jarvis ChatGPT backend

This Cloudflare Worker proxies requests to the OpenAI Responses API. The OpenAI key is stored as a Cloudflare Worker secret and is never included in the Android APK or repository.

## One-time setup
1. Create a Cloudflare account and a Worker named `jarvis-openai-proxy` (or let Wrangler create it on first deploy).
2. In GitHub repository Settings → Secrets and variables → Actions, add:
   - `CLOUDFLARE_API_TOKEN`: a Cloudflare API token permitted to deploy Workers.
   - `CLOUDFLARE_ACCOUNT_ID`: your Cloudflare account ID.
3. In Cloudflare Workers & Pages → jarvis-openai-proxy → Settings → Variables and Secrets, add secret `OPENAI_API_KEY` with your OpenAI API key.
4. Push a change under `backend/` or manually run the “Deploy Jarvis ChatGPT backend” workflow.
5. Test `https://jarvis-openai-proxy.<your-subdomain>.workers.dev/health`.

## API
- `GET /health` — health check.
- `POST /chat` — accepts `{"message":"..." }` or Responses API continuation fields `{"input":[...],"previous_response_id":"..." }`.

The Worker exposes a small initial function surface. The Android app must execute returned device function calls locally and return their outputs in a subsequent request. Add new Android capabilities only with explicit permission checks and confirmation for sensitive actions.

## Security
Never commit API keys. Rotate a key immediately if it is exposed. Restrict the Cloudflare token to the minimum Workers deployment permissions. API usage is billed separately by OpenAI.
