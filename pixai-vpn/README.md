# PixAI VPN

Persian AI chat assistant for learning about network protocols and configuring a server the user owns or is authorized to manage.

## Stack
- Cloudflare Worker
- Cloudflare Workers AI binding (`AI`)
- Static frontend served from `public/`
- Model: `@cf/zai-org/glm-4.7-flash`

## Local development
```bash
npm install
npx wrangler dev
```

## Deploy
```bash
npx wrangler deploy
```

The Wrangler config declares the Workers AI binding and static assets. Cloudflare's Workers AI free allocation is 10,000 Neurons per day; on the Free plan, requests stop when the free allowance is exceeded. On a Paid Workers plan, usage beyond the daily free allocation is billable. Check the account's plan and usage before enabling production traffic.

## Important limitation
This project does not create VPN servers or provide egress locations. Cloudflare Workers hosts the web app and runs the language model. A real connection requires an independently operated server and valid server details. The assistant must not invent working server credentials or claim to test a server it cannot access.
