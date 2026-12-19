// Compiles Svelte 5 components (*.svelte) and rune modules (*.svelte.ts) for esbuild.
// Kept in the project instead of a plugin package: it only calls the Svelte compiler.
import { transform } from 'esbuild';
import { readFile } from 'node:fs/promises';
import path from 'node:path';
import { compile, compileModule } from 'svelte/compiler';

export function sveltePlugin() {
  const css = new Map();
  return {
    name: 'svelte',
    setup(build) {
      const toMessage = (w, file, source) => ({
        text: `${w.message} (${w.code})`,
        location: w.start ? { file, line: w.start.line, column: w.start.column, lineText: source.split('\n')[w.start.line - 1] } : null,
      });

      build.onLoad({ filter: /\.svelte$/ }, async ({ path: file }) => {
        const source = await readFile(file, 'utf8');
        const name = path.relative(process.cwd(), file);
        try {
          const r = compile(source, { filename: name, generate: 'client', css: 'external', runes: true, dev: false });
          let contents = r.js.code;
          if (r.css?.code) {
            css.set(`${file}.css`, r.css.code);
            contents += `\nimport ${JSON.stringify(`${file}.css`)};`;
          }
          return { contents, loader: 'js', resolveDir: path.dirname(file), warnings: r.warnings.map((w) => toMessage(w, name, source)) };
        } catch (e) {
          return { errors: [toMessage(e, name, source)] };
        }
      });
      build.onResolve({ filter: /\.svelte\.css$/ }, (a) => ({ path: a.path, namespace: 'svelte-css' }));
      build.onLoad({ filter: /.*/, namespace: 'svelte-css' }, (a) => ({ contents: css.get(a.path), loader: 'css', resolveDir: path.dirname(a.path) }));

      build.onLoad({ filter: /\.svelte\.ts$/ }, async ({ path: file }) => {
        const source = await readFile(file, 'utf8');
        const js = await transform(source, { loader: 'ts', target: 'es2022', sourcefile: file });
        const r = compileModule(js.code, { filename: path.relative(process.cwd(), file), generate: 'client', dev: false });
        return { contents: r.js.code, loader: 'js', resolveDir: path.dirname(file) };
      });
    },
  };
}
