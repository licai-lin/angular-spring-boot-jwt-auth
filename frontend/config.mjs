import { writeFileSync } from 'node:fs';
const origin = process.env.API_ORIGIN || 'http://localhost:8087';
const url = new URL(origin);
if (
  origin !== url.origin ||
  (url.protocol !== 'https:' && (process.env.VERCEL || origin !== 'http://localhost:8087'))
) {
  throw new Error('Set API_ORIGIN to the HTTPS API origin without a trailing slash.');
}
writeFileSync('src/api-origin.ts', 'export const apiOrigin = ' + JSON.stringify(origin) + ';\n');
