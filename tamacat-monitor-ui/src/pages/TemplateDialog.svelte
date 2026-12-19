<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { query } from '../lib/zabbix';
  import WriteDialog, { type WriteResponse } from '../app/WriteDialog.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import RemoteSelect from '@tamacat/svelte-ui/RemoteSelect.svelte';
  import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';
  import type { Host } from './host-api.ts';

  /**
   * Links a template to a host, unlinks it (its items, triggers and graphs stay on the host), or unlinks
   * and clears (they are deleted). Templates that cannot be linked are listed with the reason.
   */
  let { serverId, host, onclose, ondone }: { serverId: number; host: Host; onclose: () => void; ondone: (message: string) => void } = $props();

  const MODES = [
    { id: 'link', label: 'template.link', help: 'template.linkHelp', done: 'template.linked' },
    { id: 'unlink', label: 'template.unlink', help: 'template.unlinkHelp', done: 'template.unlinked' },
    { id: 'clear', label: 'template.unlinkClear', help: 'template.unlinkClearHelp', done: 'template.cleared' },
  ] as const;

  let linked = $state.raw<Choice[]>([]);
  let error = $state('');
  // raw: compared by identity with the entries of MODES
  let mode = $state.raw<(typeof MODES)[number]>(MODES[0]);
  let template = $state.raw<Choice | null>(null);
  const base = $derived(`/api/zabbix/servers/${serverId}/hosts/${host.hostId}/templates`);

  $effect(() => {
    api.get<{ templateId: number; name: string }[]>(base)
      .then((r) => (linked = r.map((x) => ({ value: String(x.templateId), label: x.name }))))
      .catch((e) => (error = errorText(e)));
  });

  /** a server can have hundreds of templates */
  async function search(q: string, limit: number): Promise<Choice[]> {
    const r = await api.get<{ templateId: number; name: string; itemCount: number; reason: string | null }[]>(`/api/zabbix/servers/${serverId}/templates` + query({ q, limit: limit + linked.length }));
    return r
      .map((x) => ({ value: String(x.templateId), label: x.name, description: x.reason ? t(x.reason) : t('template.items', { n: x.itemCount }), disabled: x.reason !== null }))
      .filter((x) => !linked.some((l) => l.value === x.value))
      .slice(0, limit);
  }

  const run = (preview: boolean): Promise<WriteResponse> =>
    mode.id === 'link'
      ? api.post(base, { templateId: Number(template?.value), expectedHost: host.host, preview })
      : api.del(`${base}/${template?.value}` + query({ expectedHost: host.host, clear: mode.id === 'clear', preview }));
</script>

<WriteDialog title={t('template.title', { host: host.name })} input={[mode.id, template?.value]} danger={mode.id === 'clear'} ready={template !== null} {run} {onclose}
  ondone={() => ondone(t(mode.done, { name: template?.label ?? '', host: host.name }))}>
  {#if error}<Alert tone="bad">{error}</Alert>{/if}
  <Field group label={t('template.operation')}>
    {#each MODES as m (m.id)}
      <label class="check">
        <input type="radio" name="mode" checked={mode === m} disabled={m.id !== 'link' && linked.length === 0} onchange={() => { mode = m; template = null; }} />
        <span>{t(m.label)}<br /><span class="muted small">{t(m.help)}</span></span>
      </label>
    {/each}
  </Field>
  {#if mode.id === 'link'}
    <Field group label={t('template.template')} help={t('template.limits')}>
      <RemoteSelect label={t('template.template')} placeholder={t('template.choose')} value={template} onchange={(c) => (template = c)} {search} {errorText} />
    </Field>
  {:else}
    <Field label={t('template.template')}>
      <select value={template?.value ?? ''} onchange={(e) => (template = linked.find((x) => x.value === e.currentTarget.value) ?? null)}>
        <option value="" disabled>{t('template.choose')}</option>
        {#each linked as x (x.value)}<option value={x.value}>{x.label}</option>{/each}
      </select>
    </Field>
  {/if}
  {#if mode.id === 'clear'}<Alert tone="warn">{t('template.clearWarning')}</Alert>{/if}
</WriteDialog>
