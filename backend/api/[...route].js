const crypto = require('crypto');

const bearer = (t) => ({ Authorization: 'Bearer ' + t });

// Only these providers and paths can be reached through the backend.
const PROVIDERS = {
  vercel: {
    base: 'https://api.vercel.com/',
    env: 'VERCEL_TOKEN',
    auth: bearer,
    extra: {},
    allow: [new RegExp('^v[0-9]+/(projects|deployments|user)(/|$)')],
  },
  supabase: {
    base: 'https://api.supabase.com/',
    env: 'SUPABASE_ACCESS_TOKEN',
    auth: bearer,
    extra: {},
    allow: [new RegExp('^v1/projects(/|$)')],
  },
  github: {
    base: 'https://api.github.com/',
    env: 'GITHUB_TOKEN',
    auth: bearer,
    extra: { Accept: 'application/vnd.github+json', 'X-GitHub-Api-Version': '2022-11-28' },
    allow: [
      new RegExp('^user(/repos)?$'),
      new RegExp('^repos/[^/]+/[^/]+/actions/(runs|secrets)(/|$)'),
    ],
  },
  anthropic: {
    base: 'https://api.anthropic.com/',
    env: 'ANTHROPIC_API_KEY',
    auth: (t) => ({ 'x-api-key': t }),
    extra: { 'anthropic-version': '2023-06-01' },
    allow: [new RegExp('^v1/messages$')],
  },
};

function safeEqual(a, b) {
  const x = Buffer.from(String(a));
  const y = Buffer.from(String(b));
  return x.length === y.length && crypto.timingSafeEqual(x, y);
}

// Read-only mode still lets SQL that only reads through.
function isReadQuery(rest, body) {
  if (!rest.endsWith('/database/query') || !body) return false;
  try {
    const q = String(JSON.parse(body).query || '').trim().toLowerCase();
    return q.startsWith('select') || q.startsWith('with') || q.startsWith('explain');
  } catch (e) {
    return false;
  }
}

module.exports = async (req, res) => {
  res.setHeader('Cache-Control', 'no-store');

  const key = process.env.COMMANDER_KEY || '';
  if (key.length < 24) {
    return res.status(500).json({ error: 'COMMANDER_KEY is missing or shorter than 24 characters' });
  }
  const header = req.headers.authorization || '';
  const given = header.startsWith('Bearer ') ? header.slice(7) : '';
  if (!safeEqual(given, key)) return res.status(401).json({ error: 'Unauthorized' });

  const readOnly = ['1', 'true'].includes(String(process.env.READ_ONLY || '').toLowerCase());
  const url = new URL(req.url, 'http://localhost');
  const parts = url.pathname.slice(5).split('/'); // strip "/api/"
  const provider = parts[0];
  const rest = parts.slice(1).join('/');

  if (provider === 'status') {
    return res.status(200).json({
      vercel: !!process.env.VERCEL_TOKEN,
      supabase: !!process.env.SUPABASE_ACCESS_TOKEN,
      github: !!process.env.GITHUB_TOKEN,
      anthropic: !!process.env.ANTHROPIC_API_KEY,
      readOnly,
    });
  }

  const p = PROVIDERS[provider];
  if (!p) return res.status(404).json({ error: 'Unknown provider' });
  if (!['GET', 'POST', 'PUT'].includes(req.method)) {
    return res.status(405).json({ error: 'Method not allowed' });
  }
  if (!p.allow.some((r) => r.test(rest))) {
    return res.status(403).json({ error: 'Path not allowed' });
  }
  const token = process.env[p.env];
  if (!token) return res.status(503).json({ error: p.env + ' is not set on the backend' });

  let body;
  if (req.method !== 'GET' && req.body !== undefined && req.body !== '') {
    body = typeof req.body === 'string' ? req.body : JSON.stringify(req.body);
  }
  const write = req.method !== 'GET';
  if (readOnly && write && !isReadQuery(rest, body)) {
    console.log(JSON.stringify({ t: new Date().toISOString(), blocked: true, m: req.method, p: provider + '/' + rest }));
    return res.status(403).json({ error: 'Read-only mode is on' });
  }

  try {
    const headers = Object.assign({}, p.extra, p.auth(token));
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    const upstream = await fetch(p.base + rest + url.search, { method: req.method, headers, body });
    const text = await upstream.text();
    if (write) {
      console.log(JSON.stringify({ t: new Date().toISOString(), m: req.method, p: provider + '/' + rest, s: upstream.status }));
    }
    res.status(upstream.status);
    res.setHeader('Content-Type', upstream.headers.get('content-type') || 'application/json');
    return res.send(text);
  } catch (e) {
    return res.status(502).json({ error: 'Upstream request failed' });
  }
};
