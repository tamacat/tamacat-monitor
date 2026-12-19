<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import { query } from '../lib/zabbix';
  import { useServers } from '../app/servers.svelte.ts';
  import ServerSelect from '../app/ServerSelect.svelte';
  import WriteDialog, { type WriteResponse } from '../app/WriteDialog.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import { groupServers, type GroupChange } from './group-api.ts';

  /** The dialog for a change; created anew for each one. */
  let { change, onclose, ondone }: { change: GroupChange; onclose: () => void; ondone: (message: string) => void } = $props();

  const writable = $derived(groupServers(useServers().list));
  let serverId = $state<number | null>(untrack(() => (change.kind === 'create' ? null : change.serverId)));
  let name = $state(untrack(() => (change.kind === 'create' ? '' : change.group.name)));

  function save(preview: boolean): Promise<WriteResponse> {
    const base = `/api/zabbix/servers/${serverId}/hostgroups`;
    return change.kind === 'create' ? api.post(base, { name, preview }) : api.put(`${base}/${change.group.groupId}`, { expectedName: change.group.name, name, preview });
  }
</script>

{#if change.kind === 'delete'}
  {@const { group, serverName } = change}
  <WriteDialog title={t('hostgroup.deleteTitle')} input="delete" danger {onclose}
    run={(preview) => api.del(`/api/zabbix/servers/${serverId}/hostgroups/${group.groupId}` + query({ expectedName: group.name, preview }))}
    ondone={() => ondone(t('hostgroup.deleted', { name: group.name }))}>
    <p>{t('hostgroup.deleteConfirm', { name: group.name, server: serverName })}</p>
  </WriteDialog>
{:else}
  <WriteDialog title={t(change.kind === 'create' ? 'hostgroup.create' : 'hostgroup.rename')} input={[serverId, name]} {onclose} run={save}
    ready={serverId !== null && name !== '' && (change.kind === 'create' || name !== change.group.name)}
    ondone={() => ondone(t(change.kind === 'create' ? 'hostgroup.created' : 'hostgroup.renamed', { name }))}>
    {#if change.kind === 'create'}
      <Field label={t('field.server')} help={t('write.writableOnly')}><ServerSelect servers={writable} value={serverId} onchange={(id) => (serverId = id)} /></Field>
    {/if}
    <Field label={t('field.name')} help={t('hostgroup.nameRule')}><input type="text" bind:value={name} /></Field>
  </WriteDialog>
{/if}

<style>
  p {
    margin: 0;
  }
</style>
