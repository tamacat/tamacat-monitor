<script lang="ts" module>
  /** A host group of a server, for a user or a tenant. */
  export interface GroupScope {
    serverId: number;
    serverName: string;
    groupId: string;
    groupName: string;
    includeSubgroups: boolean;
  }
</script>

<script lang="ts">
  import { errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { searchServerHostGroups } from '../lib/zabbix';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import RemoteMultiSelect from '@tamacat/svelte-ui/RemoteMultiSelect.svelte';
  import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';

  /** Host groups of several servers. They can be thousands: searched per server, and added as they are chosen. */
  let { rows = $bindable(), servers, empty }: { rows: GroupScope[]; servers: { id: number; name: string }[]; empty: string } = $props();

  let server = $state<number | null>(null);
  const chosen = $derived(rows.filter((r) => r.serverId === server).map((r) => ({ value: r.groupId, label: r.groupName })));

  /** The groups chosen for the server: new ones are added at the end, the others keep their place. */
  function choose(id: number, groups: Choice[]) {
    const kept = rows.filter((r) => r.serverId !== id || groups.some((g) => g.value === r.groupId));
    const added = groups.filter((g) => !chosen.some((c) => c.value === g.value));
    const serverName = servers.find((s) => s.id === id)?.name ?? `#${id}`;
    rows = [...kept, ...added.map((g) => ({ serverId: id, serverName, groupId: g.value, groupName: g.label, includeSubgroups: false }))];
  }
</script>

<div class="grid-2">
  <Field label={t('field.server')}>
    <select value={server === null ? '' : String(server)} onchange={(e) => (server = Number(e.currentTarget.value))}>
      <option value="" disabled>{t(servers.length === 0 ? 'user.assignments.noServer' : 'user.assignments.chooseServer')}</option>
      {#each servers as s (s.id)}<option value={String(s.id)}>{s.name}</option>{/each}
    </select>
  </Field>
  <Field group label={t('field.hostGroups')}>
    <RemoteMultiSelect label={t('field.hostGroups')} placeholder={t('user.assignments.chooseGroups')} {errorText} chips={false} disabled={server === null}
      search={searchServerHostGroups(server ?? 0)} values={chosen} onchange={(v) => { if (server !== null) choose(server, v); }} />
  </Field>
</div>
{#if rows.length === 0}<span class="muted">{empty}</span>{:else}
  <ul>
    {#each rows as r, i (`${r.serverId}:${r.groupId}`)}
      <li>
        <span class="name"><b>{r.groupName}</b> <span class="muted small">{r.serverName}</span></span>
        <label class="check"><input type="checkbox" bind:checked={r.includeSubgroups} aria-label="{t('field.includeSubgroups')}: {r.groupName}" />{t('field.includeSubgroups')}</label>
        <button type="button" class="ghost icon" aria-label="{t('action.remove')}: {r.groupName}" onclick={() => rows.splice(i, 1)}><Icon name="close" /></button>
      </li>
    {/each}
  </ul>
{/if}

<style>
  ul {
    margin: 0;
    padding: 0;
    list-style: none;
  }
  li {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 4px 12px;
    padding: 4px 0;
    border-bottom: 1px solid var(--border);
  }
  .name {
    flex: 1 1 200px;
    min-width: 0;
    overflow-wrap: anywhere;
  }
</style>
