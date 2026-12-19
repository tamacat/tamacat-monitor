<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import type { Tenant } from './tenant-api.ts';
  import TenantForm from './TenantForm.svelte';
  import TenantStatus from './TenantStatus.svelte';

  let rows = $state.raw<Tenant[]>([]);
  let loading = $state(false);
  let creating = $state(false);

  async function load() {
    loading = true;
    try {
      rows = await api.get<Tenant[]>('/api/tenants');
    } catch (e) {
      flash('bad', errorText(e));
    } finally {
      loading = false;
    }
  }
  void load();

  const columns: Column<Tenant>[] = [
    { id: 'code', header: t('tenant.code'), text: (x) => x.code, cell: code, rowHeader: true, width: 160 },
    { id: 'name', header: t('field.name'), text: (x) => x.name, width: 220 },
    { id: 'status', header: t('field.status'), text: (x) => t(`tenant.status.${x.status}`), cell: status, enumerated: true, width: 120 },
    { id: 'scopes', header: t('tenant.scopes'), text: (x) => String(x.scopeCount), filter: false, sort: (x) => x.scopeCount, width: 100 },
    { id: 'contact', header: t('tenant.contactName'), text: (x) => x.contactName ?? '', width: 160 },
    { id: 'updated', header: t('tenant.updatedAt'), text: (x) => formatDateTime(x.updatedAt), sort: (x) => x.updatedAt, width: 170 },
  ];
</script>

{#snippet code(x: Tenant)}<a href={url(`/tenants?id=${x.tenantId}`)}>{x.code}</a>{/snippet}
{#snippet status(x: Tenant)}<TenantStatus status={x.status} />{/snippet}

<Shell active="/tenants" title={t('nav.tenants')} path={[{ text: t('nav.tenants'), href: '/tenants' }]}>
  {#snippet description()}{t('tenant.pageHelp')}{/snippet}
  {#snippet actions()}
    <ReloadButton {loading} onclick={() => void load()} />
    <button type="button" class="primary" onclick={() => (creating = true)}>{t('tenant.create')}</button>
  {/snippet}
  <DataTable tableId="tenants" {rows} {columns} {loading} key={(x) => String(x.tenantId)} empty={t('tenant.empty')} defaultSort={{ column: 'code', descending: false }} />
</Shell>
{#if creating}
  <!-- continues on the new tenant's page, where the ranges are set next -->
  <TenantForm onclose={() => (creating = false)} onsaved={(x) => {
    flashNextPage('success', t('tenant.saved', { name: x.name }));
    window.location.href = url(`/tenants?id=${x.tenantId}`);
  }} />
{/if}
