<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import type { User } from '../lib/types';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { secondFactorText, statusText } from './user-api.ts';
  import UserForm from './UserForm.svelte';
  import UserRoles from './UserRoles.svelte';
  import UserStatus from './UserStatus.svelte';

  let rows = $state.raw<User[]>([]);
  let loading = $state(false);
  let creating = $state(false);

  async function load() {
    loading = true;
    try {
      rows = await api.get<User[]>('/api/users');
    } catch (e) {
      flash('bad', errorText(e));
    } finally {
      loading = false;
    }
  }
  void load();

  const columns: Column<User>[] = [
    { id: 'loginId', header: t('field.loginId'), text: (u) => u.loginId, cell: login, rowHeader: true, width: 180 },
    { id: 'displayName', header: t('field.displayName'), text: (u) => u.displayName, width: 180 },
    { id: 'email', header: t('field.email'), text: (u) => u.email ?? '', hidden: true, width: 200 },
    { id: 'roles', header: t('field.roles'), text: (u) => u.roles.map((r) => t(`role.${r}`)).join(', '), cell: roles, width: 230 },
    { id: 'status', header: t('field.status'), text: statusText, cell: status, enumerated: true, width: 170 },
    { id: 'mfa', header: t('mfa.column'), text: secondFactorText, enumerated: true, width: 190 },
    { id: 'lastLogin', header: t('field.lastLogin'), text: (u) => formatDateTime(u.lastLoginAt), sort: (u) => u.lastLoginAt ?? '', width: 170 },
  ];
</script>

{#snippet login(u: User)}<a href={url(`/users?id=${u.userId}`)}>{u.loginId}</a>{/snippet}
{#snippet roles(u: User)}<UserRoles user={u} />{/snippet}
{#snippet status(u: User)}<UserStatus user={u} />{/snippet}

<Shell active="/users" title={t('nav.users')} path={[{ text: t('nav.users'), href: '/users' }]}>
  {#snippet description()}{t('user.pageHelp')}{/snippet}
  {#snippet actions()}
    <ReloadButton {loading} onclick={() => void load()} />
    <button type="button" class="primary" onclick={() => (creating = true)}>{t('user.create')}</button>
  {/snippet}
  <DataTable tableId="users" {rows} {columns} {loading} key={(u) => String(u.userId)} empty="-" defaultSort={{ column: 'loginId', descending: false }} />
</Shell>
{#if creating}
  <!-- continues on the new user's page, where the assignments are set next -->
  <UserForm onclose={() => (creating = false)} onsaved={(u) => {
    flashNextPage('success', t('user.saved', { name: u.loginId }));
    window.location.href = url(`/users?id=${u.userId}`);
  }} />
{/if}
