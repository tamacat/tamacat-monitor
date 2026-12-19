// Builds one ES module bundle (+ CSS) per page into dist/static/js; shared code goes to chunks/.
// tamacat-monitor-admin packages dist/ into the WAR.
import * as esbuild from 'esbuild';
import { rmSync, writeFileSync } from 'node:fs';

import { sveltePlugin } from '@tamacat/svelte-ui/esbuild-plugin';

const pages = ['login', 'home', 'account', 'users', 'servers', 'problems', 'hosts', 'hostgroups', 'items', 'alerts', 'actions', 'server', 'latest', 'history', 'proxies', 'tenants'];
rmSync('dist', { recursive: true, force: true });

const result = await esbuild.build({
  entryPoints: Object.fromEntries(pages.map((p) => [p, `src/pages/${p}.ts`])),
  outdir: 'dist/static/js',
  bundle: true,
  splitting: true,
  format: 'esm',
  target: ['es2022'],
  conditions: ['svelte', 'browser', 'production'],
  minify: true,
  sourcemap: false,
  legalComments: 'linked',
  chunkNames: 'chunks/[name]-[hash]',
  plugins: [sveltePlugin()],
  metafile: true,
  logLevel: 'info',
});
writeFileSync('dist/meta.json', JSON.stringify(result.metafile));
