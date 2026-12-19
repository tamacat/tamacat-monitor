<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import { query } from '../lib/zabbix';
  import { useServers, writableServers } from '../app/servers.svelte.ts';
  import ServerSelect from '../app/ServerSelect.svelte';
  import WriteDialog, { type WriteResponse } from '../app/WriteDialog.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import { emptyItem, itemBody, itemInput, type ItemChange } from './item-api.ts';
  import ItemForm from './ItemForm.svelte';

  /** The dialog for a change; created anew for each one. */
  let { change, onclose, ondone }: { change: ItemChange; onclose: () => void; ondone: (message: string) => void } = $props();

  const writable = $derived(writableServers(useServers().list));
  // a new item starts with the server (and host) of the list it is created from
  let serverId = $state(untrack(() => change.serverId));
  let value = $state(untrack(() => (change.kind === 'edit' ? itemInput(change.detail) : emptyItem(change.kind === 'create' ? change.host : null))));

  function save(preview: boolean): Promise<WriteResponse> {
    const base = `/api/zabbix/servers/${serverId}/items`;
    if (change.kind !== 'edit') return api.post(base, { ...itemBody(value), preview });
    const i = change.detail.item;
    return api.put(`${base}/${i.itemId}`, { ...itemBody(value), expectedKey: i.key, expectedName: i.name, preview });
  }
</script>

{#if change.kind === 'delete'}
  {@const { item } = change}
  <WriteDialog title={t('item.deleteTitle')} input="delete" danger {onclose}
    run={(preview) => api.del(`/api/zabbix/servers/${serverId}/items/${item.itemId}` + query({ expectedKey: item.key, preview }))}
    ondone={() => ondone(t('item.deleted', { name: item.name }))}>
    <p>{t('item.deleteConfirm', { name: item.name, host: item.hostName })}</p>
  </WriteDialog>
{:else}
  <WriteDialog title={t(change.kind === 'create' ? 'item.create' : 'item.edit')} input={{ serverId, value }} ready={value.host !== null} {onclose} run={save}
    ondone={() => ondone(t(change.kind === 'create' ? 'item.created' : 'item.updated', { name: value.name }))}>
    {#if change.kind === 'create'}
      <Field label={t('field.server')} help={t('item.writableServers')}>
        <ServerSelect servers={writable} value={serverId} onchange={(id) => { serverId = id; value.host = null; }} />
      </Field>
    {/if}
    <ItemForm {serverId} bind:value editing={change.kind === 'edit'} />
  </WriteDialog>
{/if}

<style>
  p {
    margin: 0;
  }
</style>
