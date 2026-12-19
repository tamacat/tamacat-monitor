<script lang="ts">
  import { untrack } from 'svelte';
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import ConfirmDialog from '../app/ConfirmDialog.svelte';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import { MultiList } from '../app/multi.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Menu from '@tamacat/svelte-ui/Menu.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import Tabs from '@tamacat/svelte-ui/Tabs.svelte';
  import type { Problem } from './dashboard-api.ts';
  import type { Host } from './host-api.ts';
  import type { TenantDetail, TenantScope } from './tenant-api.ts';
  import TenantForm from './TenantForm.svelte';
  import TenantHosts from './TenantHosts.svelte';
  import TenantProblems from './TenantProblems.svelte';
  import TenantScopes from './TenantScopes.svelte';
  import TenantStatus from './TenantStatus.svelte';

  let { tenantId }: { tenantId: number } = $props();

  let detail = $state.raw<TenantDetail | null>(null);
  let error = $state('');
  let dialog = $state<'edit' | 'scopes' | 'delete' | null>(null);
  let tab = $state('scopes');
  const x = $derived(detail?.tenant);

  // what the tenant sees: read when its tab is opened
  const hosts = untrack(() => new MultiList<Host>(`/api/tenants/${tenantId}/hosts`, 500));
  const problems = untrack(() => new MultiList<Problem>(`/api/tenants/${tenantId}/problems`, 500));

  function open(id: string) {
    tab = id;
    const list = { hosts, problems }[id];
    if (list && !list.searched) void list.fetch({}, []);
  }

  async function load() {
    try {
      detail = await api.get<TenantDetail>(`/api/tenants/${tenantId}`);
      document.title = `${detail.tenant.name} - ${t('nav.tenants')}`;
    } catch (e) {
      error = errorText(e);
    }
  }
  $effect(() => void load());

  function done(message: string) {
    dialog = null;
    flash('ok', message);
    void load();
  }

  function deleted(name: string) {
    flashNextPage('success', t('tenant.deleted', { name }));
    window.location.href = url('/tenants');
  }

  const columns: Column<TenantScope>[] = [
    { id: 'ref', header: t('field.hostGroup'), text: (s) => s.refName, rowHeader: true },
    { id: 'source', header: t('field.server'), text: (s) => s.sourceName ?? '', cell: source },
    { id: 'type', header: t('tenant.scopeType'), text: (s) => t(`tenant.scopeType.${s.scopeType}`) },
    { id: 'sub', header: t('field.includeSubgroups'), text: (s) => t(s.includeSubgroups ? 'common.yes' : 'common.no') },
  ];
</script>

{#snippet source(s: TenantScope)}{#if s.sourceName}{s.sourceName}{:else}<Status tone="warn">{t('tenant.sourceGone', { id: s.sourceId })}</Status>{/if}{/snippet}

<Shell active="/tenants" title={x?.name ?? t(error ? 'nav.tenants' : 'common.loading')} path={[{ text: t('nav.tenants'), href: '/tenants' }, { text: x?.name ?? '...', href: '' }]}>
  {#snippet description()}{x?.code ?? ''}{/snippet}
  {#snippet actions()}
    {#if x}
      <Menu align="end" items={[{ id: 'delete', text: t('action.delete') }]} onselect={() => (dialog = 'delete')}>
        {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
      </Menu>
      <button type="button" class="primary" onclick={() => (dialog = 'edit')}>{t('action.edit')}</button>
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !detail}<Spinner />{/if}
  {#if detail && x}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.status')}</dt><dd><TenantStatus status={x.status} /></dd></div>
        <div><dt>{t('tenant.contactName')}</dt><dd>{x.contactName || '-'}</dd></div>
        <div><dt>{t('tenant.contactEmail')}</dt><dd>{x.contactEmail || '-'}</dd></div>
        <div><dt>{t('tenant.updatedAt')}</dt><dd>{formatDateTime(x.updatedAt)}</dd></div>
        <div><dt>{t('field.description')}</dt><dd>{x.description || '-'}</dd></div>
      </dl>
    </Section>
    <Tabs active={tab} onchange={open} tabs={[
      { id: 'scopes', label: `${t('tenant.scopes')} (${detail.scopes.length})` },
      { id: 'hosts', label: t('nav.hosts') },
      { id: 'problems', label: t('nav.problems') },
    ]} />
    {#if tab === 'hosts'}<TenantHosts list={hosts} />{:else if tab === 'problems'}<TenantProblems list={problems} />{:else}
      <Section title={t('tenant.scopes')} help={t('tenant.scopesHelp')}>
        {#snippet actions()}<button type="button" onclick={() => (dialog = 'scopes')}>{t('tenant.editScopes')}</button>{/snippet}
        <SimpleTable rows={detail.scopes} {columns}>{#snippet empty()}{t('tenant.noScopes')}{/snippet}</SimpleTable>
      </Section>
    {/if}
  {/if}
</Shell>
{#if detail && x}
  {@const { name } = x}
  {@const onclose = () => (dialog = null)}
  {#if dialog === 'edit'}<TenantForm tenant={x} {onclose} onsaved={(s) => done(t('tenant.saved', { name: s.name }))} />
  {:else if dialog === 'scopes'}
    <!-- the hosts and problems are read again with the new ranges -->
    <TenantScopes {detail} {onclose} ondone={() => { hosts.clear(); problems.clear(); done(t('tenant.scopesSaved', { name })); }} />
  {:else if dialog === 'delete'}
    <ConfirmDialog title={t('tenant.deleteTitle')} text={t('tenant.deleteConfirm', { name })} confirmLabel={t('action.delete')} {onclose}
      run={() => api.del(`/api/tenants/${tenantId}`)} ondone={() => deleted(name)} />
  {/if}
{/if}
