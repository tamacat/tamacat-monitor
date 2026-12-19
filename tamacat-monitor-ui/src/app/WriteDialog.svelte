<script lang="ts" module>
  export interface Change {
    table: string;
    operation: 'insert' | 'update' | 'delete';
    id: number;
    before: Record<string, string>;
    after: Record<string, string>;
  }

  export interface WriteResponse {
    preview: boolean;
    changes: Change[];
    id?: number;
  }
</script>

<script lang="ts">
  import type { Snippet } from 'svelte';
  import { ApiError, errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';

  /**
   * A change to a Zabbix DB in two steps: the preview (a dry run, rolled back) shows the rows that will be
   * changed, then it is applied. Changing the input makes the preview invalid.
   */
  let { title, input, danger = false, ready = true, run, onclose, ondone, children }: {
    title: string;
    /** what is written: a change of it requires a new preview */
    input: unknown;
    danger?: boolean;
    /** the input is complete enough to be previewed */
    ready?: boolean;
    run: (preview: boolean) => Promise<WriteResponse>;
    onclose: () => void;
    ondone: (r: WriteResponse) => void;
    children?: Snippet;
  } = $props();

  const key = $derived(JSON.stringify(input));
  let preview = $state.raw<{ key: string; changes: Change[] } | null>(null);
  let error = $state.raw<unknown>(null);
  let writing = $state(false);
  const changes = $derived(preview?.key === key ? preview.changes : null);
  const fieldErrors = $derived(error instanceof ApiError ? [...new Set(Object.values(error.fields))] : []);

  async function doPreview() {
    const previewed = key;
    error = null;
    preview = null;
    try {
      preview = { key: previewed, changes: (await run(true)).changes };
    } catch (e) {
      error = e;
    }
  }

  async function write() {
    writing = true;
    error = null;
    try {
      ondone(await run(false));
    } catch (e) {
      error = e;
    } finally {
      writing = false;
    }
  }

  /** The answer is below the form, which can be longer than the window. */
  const reveal = (node: HTMLElement) => node.scrollIntoView({ block: 'nearest' });

  const describe = (v: Record<string, string>) => Object.entries(v).map(([k, x]) => `${k}=${x}`).join(', ');
</script>

<Modal {title} wide {onclose} locked={writing} canConfirm={ready} onconfirm={doPreview}>
  {@render children?.()}
  {#if error !== null}
    <div {@attach reveal}>
      <Alert tone="bad">
        {errorText(error)}
        {#if fieldErrors.length > 0}<ul>{#each fieldErrors as f (f)}<li>{t(f)}</li>{/each}</ul>{/if}
      </Alert>
    </div>
  {/if}
  {#if changes}
    <section {@attach reveal}>
      <h3>{t('write.changes', { n: changes.length })}</h3>
      <div class="scroll">
        <table>
          <thead><tr><th>{t('write.operation')}</th><th>{t('write.table')}</th><th>{t('write.before')}</th><th>{t('write.after')}</th></tr></thead>
          <tbody>
            {#each changes as c, i (i)}
              <tr><td>{t(`write.op.${c.operation}`)}</td><td>{c.table} #{c.id}</td><td>{describe(c.before)}</td><td>{describe(c.after)}</td></tr>
            {/each}
          </tbody>
        </table>
      </div>
    </section>
  {:else}
    <span class="muted">{t('write.previewFirst')}</span>
  {/if}
  {#snippet actions(busy)}
    <button type="submit" disabled={busy || !ready}>{t('write.preview')}</button>
    <button type="button" class={danger ? 'danger' : 'primary'} disabled={busy || !changes} onclick={() => void write()}>{t(danger ? 'write.executeDanger' : 'write.execute')}</button>
  {/snippet}
</Modal>

<style>
  ul {
    margin: 4px 0 0;
    padding-left: 18px;
  }
  .scroll {
    max-height: 260px;
    margin-top: 6px;
    overflow: auto;
  }
  table {
    width: 100%;
    border-collapse: collapse;
    font-size: var(--fs-s);
  }
  th,
  td {
    padding: 3px 10px 3px 0;
    text-align: start;
    vertical-align: top;
    overflow-wrap: anywhere;
    border-bottom: 1px solid var(--border);
  }
  th {
    position: sticky;
    top: 0;
    background: var(--surface);
    color: var(--fg-3);
  }
  td:nth-child(-n + 2) {
    white-space: nowrap;
  }
</style>
