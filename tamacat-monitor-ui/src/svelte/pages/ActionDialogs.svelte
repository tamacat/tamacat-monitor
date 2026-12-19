<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../../lib/api';
  import { t } from '../../lib/boot';
  import { query, type ServerRef } from '../../lib/zabbix';
  import WriteDialog, { type WriteResponse } from '../app/WriteDialog.svelte';
  import { complete, emptyAction, type ActionChange } from './action-api.ts';
  import ActionForm from './ActionForm.svelte';

  /** The dialog for a change; created anew for each one. */
  let { server, change, onclose, ondone }: { server: ServerRef; change: ActionChange; onclose: () => void; ondone: (message: string) => void } = $props();

  const base = $derived(`/api/zabbix/servers/${server.serverId}/actions`);
  let value = $state(untrack(() => (change.kind === 'edit' ? change.input : emptyAction())));
  // the name before the change, which the server compares with the current one
  const expectedName = untrack(() => value.name);

  function save(preview: boolean): Promise<WriteResponse> {
    return change.kind === 'edit' ? api.put(`${base}/${change.actionId}`, { ...value, expectedName, preview }) : api.post(base, { ...value, preview });
  }
</script>

{#if change.kind === 'delete'}
  {@const { action } = change}
  <WriteDialog title={t('actionForm.deleteTitle')} input="delete" danger {onclose}
    run={(preview) => api.del(`${base}/${action.actionId}` + query({ expectedName: action.name, preview }))}
    ondone={() => ondone(t('actionForm.deleted', { name: action.name }))}>
    <p>{t('actionForm.deleteConfirm', { name: action.name })}</p>
  </WriteDialog>
{:else}
  <WriteDialog title={t(change.kind === 'create' ? 'actionForm.create' : 'actionForm.edit')} input={value} ready={complete(value)} {onclose} run={save}
    ondone={() => ondone(t(change.kind === 'create' ? 'actionForm.created' : 'actionForm.updated', { name: value.name }))}>
    <ActionForm serverId={server.serverId} bind:value symptoms={server.zabbixVersion !== '6.0'} />
  </WriteDialog>
{/if}

<style>
  p {
    margin: 0;
  }
</style>
