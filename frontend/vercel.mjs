import { readFileSync } from 'node:fs';
import { parseEnv } from 'node:util';

function backendOrigin() {
  let value = process.env.RENDER_BACKEND_URL;
  if (!value && process.env.VERCEL !== '1') {
    try {
      value = parseEnv(readFileSync(new URL('../.env', import.meta.url), 'utf8')).RENDER_BACKEND_URL;
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
    }
  }
  let url;
  try { url = new URL(value); } catch { /* Report the expected setting below. */ }
  if (!url || url.protocol !== 'https:' || url.username || url.password || url.pathname !== '/'
      || url.search || url.hash || url.hostname.includes('replace_with') || url.hostname === 'localhost') {
    throw new Error('Set RENDER_BACKEND_URL to the deployed backend HTTPS origin, without a path or credentials.');
  }
  return url.origin;
}

const origin = backendOrigin();
export const config = {
  framework: 'angular',
  installCommand: 'npm ci',
  buildCommand: 'npm run build',
  outputDirectory: 'dist/incevault/browser',
  redirects: [{ source: '/', destination: '/login', permanent: false }],
  rewrites: [
    { source: '/api/:path*', destination: `${origin}/api/:path*` },
    // Keep asset and missing API responses distinct from Angular navigation.
    ...['/login', '/register', '/dashboard', '/admin', '/admin/reports', '/accounts/:id']
      .map(source => ({ source, destination: '/index.html' }))
  ],
  headers: [
    { source: '/api/:path*', headers: [{ key: 'Cache-Control', value: 'private, no-store' }] },
    { source: '/:path*', headers: [
      { key: 'X-Content-Type-Options', value: 'nosniff' },
      { key: 'Referrer-Policy', value: 'same-origin' },
      { key: 'Content-Security-Policy', value: "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'" }
    ] }
  ]
};
