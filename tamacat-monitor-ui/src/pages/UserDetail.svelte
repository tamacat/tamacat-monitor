<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { boot, formatDateTime, t, url } from '../lib/boot';
  import type { UserDetail, UserScope, ZabbixServer } from '../lib/types';
  import ConfirmDialog from '../app/ConfirmDialog.svelte';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Menu from '@tamacat/svelte-ui/Menu.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { hasSecondFactor, isLocked, LOCALES, secondFactorText } from './user-api.ts';
  import UserAssignments from './UserAssignments.svelte';
  import UserForm from './UserForm.svelte';
  import UserPassword from './UserPassword.svelte';
  import UserRoles from './UserRoles.svelte';
  import UserStatus from './UserStatus.svelte';

  let { userId }: { userId: number } = $props();

  let detail = $state.raw<UserDetail | null>(null);
  /** null until read; needed for the names of the assigned servers */
  let servers = $state.raw<ZabbixServer[] | null>(null);
  let error = $state('');
  let dialog = $state<string | null>(null);
  const u = $derived(detail?.user);

  async function load() {
    try {
      detail = await api.get<UserDetail>(`/api/users/${userId}`);
      document.title = `${detail.user.loginId} - ${t('nav.users')}`;
    } catch (e) {
      error = errorText(e);
    }
  }
  $effect(() => void load());
  api.get<ZabbixServer[]>('/api/servers').then((s) => (servers = s)).catch((e) => flash('bad', errorText(e)));

  function done(message: string) {
    dialog = null;
    flash('ok', message);
    void load();
  }

  async function unlock(name: string) {
    try {
      await api.post(`/api/users/${userId}/unlock`);
      done(t('user.unlocked', { name }));
    } catch (e) {
      flash('bad', errorText(e));
    }
  }

  function deleted(name: string) {
    flashNextPage('success', t('user.deleted', { name }));
    window.location.href = url('/users');
  }

  const serverName = (id: number) => servers?.find((s) => s.serverId === id)?.name ?? `#${id}`;
  const columns: Column<UserScope>[] = [
    { id: 'group', header: t('field.hostGroup'), text: (x) => x.hostgroupName, rowHeader: true },
    { id: 'server', header: t('field.server'), text: (x) => serverName(x.serverId) },
    { id: 'sub', header: t('field.includeSubgroups'), text: (x) => t(x.includeSubgroups ? 'common.yes' : 'common.no') },
  ];
</script>

<Shell active="/users" title={u?.loginId ?? t(error ? 'nav.users' : 'common.loading')} path={[{ text: t('nav.users'), href: '/users' }, { text: u?.loginId ?? '...', href: '' }]}>
  {#snippet description()}{u?.displayName ?? ''}{/snippet}
  {#snippet actions()}
    {#if u}
      <Menu align="end" onselect={(id) => (id === 'unlock' ? void unlock(u.loginId) : (dialog = id))} items={[
        { id: 'password', text: t('user.resetPassword') },
        { id: 'mfa', text: t('mfa.reset'), disabled: !hasSecondFactor(u) },
        { id: 'unlock', text: t('user.unlock'), disabled: !isLocked(u) },
        { id: 'delete', text: t('action.delete'), disabled: u.userId === boot.user?.userId, separated: true },
      ]}>
        {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
      </Menu>
      <button type="button" class="primary" onclick={() => (dialog = 'edit')}>{t('action.edit')}</button>
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !detail}<Spinner />{/if}
  {#if detail && u}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.displayName')}</dt><dd>{u.displayName}</dd></div>
        <div><dt>{t('field.email')}</dt><dd>{u.email || '-'}</dd></div>
        <div><dt>{t('field.locale')}</dt><dd>{LOCALES[u.locale] ?? u.locale}</dd></div>
        <div><dt>{t('field.roles')}</dt><dd><UserRoles user={u} /></dd></div>
        <div><dt>{t('field.status')}</dt><dd><UserStatus user={u} /></dd></div>
        <div><dt>{t('mfa.column')}</dt><dd>{#if hasSecondFactor(u)}<Status tone="ok">{secondFactorText(u)}</Status>{:else}-{/if}</dd></div>
        <div><dt>{t('field.lastLogin')}</dt><dd>{formatDateTime(u.lastLoginAt)}</dd></div>
      </dl>
    </Section>
    <Section title={t('user.assign')}>
      {#snippet actions()}<button type="button" disabled={!servers} onclick={() => (dialog = 'assign')}>{t('action.edit')}</button>{/snippet}
      {#if u.roles.includes('SYSTEM_ADMIN')}<span class="muted">{t('user.assignments.adminAll')}</span>{:else}
        <dl class="facts"><div><dt>{t('user.assignments.servers')}</dt><dd>{detail.serverIds.map(serverName).join(', ') || '-'}</dd></div></dl>
        <h3>{t('user.assignments.groups')} <span class="muted">{detail.scopes.length}</span></h3>
        <SimpleTable rows={detail.scopes} {columns}>{#snippet empty()}{t('user.assignments.noGroups')}{/snippet}</SimpleTable>
      {/if}
    </Section>
  {/if}
</Shell>
{#if detail && u}
  {@const name = u.loginId}
  {@const onclose = () => (dialog = null)}
  {#if dialog === 'edit'}<UserForm user={u} {onclose} onsaved={(s) => done(t('user.saved', { name: s.loginId }))} />
  {:else if dialog === 'password'}<UserPassword user={u} {onclose} ondone={() => done(t('user.passwordReset', { name }))} />
  {:else if dialog === 'assign' && servers}<UserAssignments {detail} {servers} {onclose} ondone={() => done(t('user.assigned', { name }))} />
  {:else if dialog === 'mfa'}
    <ConfirmDialog title={t('mfa.reset')} text={t('mfa.resetConfirm', { name })} confirmLabel={t('mfa.reset')} {onclose}
      run={() => api.post(`/api/users/${userId}/mfa/reset`)} ondone={() => done(t('mfa.resetDone', { name }))} />
  {:else if dialog === 'delete'}
    <ConfirmDialog title={t('user.deleteTitle')} text={t('user.deleteConfirm', { name })} confirmLabel={t('action.delete')} {onclose}
      run={() => api.del(`/api/users/${userId}`)} ondone={() => deleted(name)} />
  {/if}
{/if}
