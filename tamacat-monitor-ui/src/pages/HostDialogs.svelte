<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import { query } from '../lib/zabbix';
  import { useServers, writableServers } from '../app/servers.svelte.ts';
  import ServerSelect from '../app/ServerSelect.svelte';
  import WriteDialog, { type WriteResponse } from '../app/WriteDialog.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import { emptyHost, hostBody, hostInput, type HostChange } from './host-api.ts';
  import HostForm from './HostForm.svelte';
  import TemplateDialog from './TemplateDialog.svelte';

  /** The dialog for a change; created anew for each one. */
  let { change, onclose, ondone }: { change: HostChange; onclose: () => void; ondone: (message: string) => void } = $props();

  const writable = $derived(writableServers(useServers().list));
  let serverId = $state<number | null>(untrack(() => (change.kind === 'create' ? null : change.serverId)));
  let value = $state(untrack(() => (change.kind === 'edit' ? hostInput(change.detail, change.groups) : emptyHost())));

  function save(preview: boolean): Promise<WriteResponse> {
    const base = `/api/zabbix/servers/${serverId}/hosts`;
    if (change.kind !== 'edit') return api.post(base, { ...hostBody(value), preview });
    const h = change.detail.host;
    return api.put(`${base}/${h.hostId}`, { ...hostBody(value), expectedHost: h.host, expectedName: h.name, preview });
  }
</script>

{#if change.kind === 'templates'}
  <TemplateDialog serverId={change.serverId} host={change.host} {onclose} {ondone} />
{:else if change.kind === 'delete'}
  {@const { serverId: server, serverName, host } = change}
  <WriteDialog title={t('host.deleteTitle')} input="delete" danger {onclose}
    run={(preview) => api.del(`/api/zabbix/servers/${server}/hosts/${host.hostId}` + query({ expectedHost: host.host, preview }))}
    ondone={() => ondone(t('host.deleted', { name: host.name }))}>
    <p>{t('host.deleteConfirm', { name: host.name, server: serverName })}</p>
  </WriteDialog>
{:else}
  <WriteDialog title={t(change.kind === 'create' ? 'host.create' : 'host.edit')} input={{ serverId, value }} ready={serverId !== null} {onclose} run={save}
    ondone={() => ondone(t(change.kind === 'create' ? 'host.created' : 'host.updated', { name: value.name || value.host }))}>
    {#if change.kind === 'create'}
      <Field label={t('field.server')} help={t('host.writableServers')}>
        <!-- host groups belong to one server -->
        <ServerSelect servers={writable} value={serverId} onchange={(id) => { serverId = id; value.groups = []; }} />
      </Field>
    {/if}
    <HostForm {serverId} bind:value editing={change.kind === 'edit'} />
  </WriteDialog>
{/if}

<style>
  p {
    margin: 0;
  }
</style>
