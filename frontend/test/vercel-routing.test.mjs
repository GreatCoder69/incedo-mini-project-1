import { spawnSync } from 'node:child_process';
import assert from 'node:assert/strict';
import test from 'node:test';

function evaluate(url) {
  const env = { ...process.env, VERCEL: '1' };
  delete env.RENDER_BACKEND_URL;
  if (url !== undefined) env.RENDER_BACKEND_URL = url;
  return spawnSync(process.execPath, ['--input-type=module', '-e',
    "import { config } from './vercel.mjs'; console.log(JSON.stringify(config));"],
  { cwd: new URL('../', import.meta.url), env, encoding: 'utf8' });
}

test('Vercel routes API requests to the given origin and serves Angular deep links', () => {
  const result = evaluate('https://incevault-api.onrender.com/');
  assert.equal(result.status, 0, result.stderr);
  const config = JSON.parse(result.stdout);
  assert.equal(config.outputDirectory, 'dist/incevault/browser');
  assert.deepEqual(config.redirects, [{ source: '/', destination: '/login', permanent: false }]);
  assert.deepEqual(config.rewrites[0], { source: '/api/:path*', destination: 'https://incevault-api.onrender.com/api/:path*' });
  for (const source of ['/login', '/register', '/dashboard', '/admin', '/admin/reports', '/accounts/:id']) {
    assert.ok(config.rewrites.some(rule => rule.source === source && rule.destination === '/index.html'));
  }
  assert.ok(config.headers.find(rule => rule.source === '/api/:path*').headers
    .some(header => header.key === 'Cache-Control' && header.value === 'private, no-store'));
});

test('Vercel refuses missing placeholders and origins with an invalid scheme, path or credentials', () => {
  for (const value of [undefined, 'https://REPLACE_WITH_SERVICE.onrender.com', 'http://service.onrender.com',
    'https://service.onrender.com/api', 'https://login:secret@service.onrender.com']) {
    const result = evaluate(value);
    assert.notEqual(result.status, 0);
    assert.match(result.stderr, /Set RENDER_BACKEND_URL/);
    assert.doesNotMatch(result.stderr, /login:secret/);
  }
});
