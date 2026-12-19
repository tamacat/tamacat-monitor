<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import type { ZabbixServer } from '../lib/types';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import Shell from '../app/Shell.svelte';
  import Badge from '@tamacat/svelte-ui/Badge.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { checkText, modeText, savedMessage } from './server-api.ts';
  import ServerCheck from './ServerCheck.svelte';
  import ServerForm from './ServerForm.svelte';

  let rows = $state.raw<ZabbixServer[]>([]);
  let loading = $state(false);
  let creating = $state(false);

  async function load() {
    loading = true;
    try {
      rows = await api.get<ZabbixServer[]>('/api/servers');
    } catch (e) {
      flash('bad', errorText(e));
    } finally {
      loading = false;
    }
  }
  // the registered servers are few: read at once
  void load();

  const columns: Column<ZabbixServer>[] = [
    { id: 'name', header: t('field.name'), text: (s) => s.name, cell: name, rowHeader: true, width: 200 },
    { id: 'version', header: t('field.zabbixVersion'), text: (s) => s.zabbixVersion ?? '-', enumerated: true, width: 130 },
    { id: 'status', header: t('field.status'), text: (s) => (s.enabled ? checkText(s) : t('status.disabled')), cell: status, enumerated: true, width: 150 },
    { id: 'mode', header: t('field.mode'), text: modeText, cell: mode, enumerated: true, width: 120 },
    { id: 'dbUrl', header: t('field.dbUrl'), text: (s) => s.dbUrl, cell: dbUrl, width: 280 },
    { id: 'checked', header: t('field.lastChecked'), text: (s) => formatDateTime(s.lastCheckedAt), sort: (s) => s.lastCheckedAt ?? '', width: 170 },
  ];
</script>

{#snippet name(s: ZabbixServer)}<a href={url(`/servers?id=${s.serverId}`)}>{s.name}</a>{/snippet}
{#snippet status(s: ZabbixServer)}<ServerCheck server={s} />{/snippet}
{#snippet mode(s: ZabbixServer)}<Badge tone={s.writable ? 'ok' : 'muted'}>{modeText(s)}</Badge>{/snippet}
{#snippet dbUrl(s: ZabbixServer)}<code>{s.dbUrl}</code>{/snippet}

<Shell active="/servers" title={t('nav.servers')} path={[{ text: t('nav.servers'), href: '/servers' }]}>
  {#snippet description()}{t('server.pageHelp')}{/snippet}
  {#snippet actions()}
    <ReloadButton {loading} onclick={() => void load()} />
    <button type="button" class="primary" onclick={() => (creating = true)}>{t('server.create')}</button>
  {/snippet}
  <DataTable tableId="servers" {rows} {columns} {loading} key={(s) => String(s.serverId)} empty={t('server.empty')} defaultSort={{ column: 'name', descending: false }} />
</Shell>
{#if creating}
  <ServerForm onclose={() => (creating = false)} onsaved={(s) => {
    flashNextPage(s.lastStatus === 'OK' ? 'success' : 'warning', savedMessage(s));
    window.location.href = url(`/servers?id=${s.serverId}`);
  }} />
{/if}
