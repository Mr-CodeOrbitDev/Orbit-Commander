# Commander backend

A small Vercel serverless function. It holds your provider tokens and forwards only the calls the app needs. The phone keeps one key (`COMMANDER_KEY`) and no Vercel, Supabase, GitHub or Anthropic token.

## Set up

1. In Vercel, import this repo as a new project and set **Root Directory** to `backend`.
2. Add these environment variables (Production):

| Name | Value |
| --- | --- |
| `COMMANDER_KEY` | A long random string, at least 24 characters. Paste the same string into the app. |
| `VERCEL_TOKEN` | Vercel token with access to your projects |
| `SUPABASE_ACCESS_TOKEN` | Supabase personal access token |
| `GITHUB_TOKEN` | GitHub token with repo, Actions and Secrets access |
| `ANTHROPIC_API_KEY` | Optional. Enables the Assistant tab |
| `READ_ONLY` | Optional. Set to `1` to block every change on the server |

3. Deploy, then in the app open **Settings, Backend** and enter the project URL and the key.

## Safety notes

- Anyone with `COMMANDER_KEY` can use the tokens' read and write access. To revoke a lost phone, change `COMMANDER_KEY` and redeploy.
- Use fine-grained tokens limited to the projects you manage.
- Only GET, POST and PUT are forwarded, only to the allowed API paths in `api/[...route].js`. Delete calls are not forwarded.
- Changes are logged (method, path, status, never values) in the Vercel function logs.
