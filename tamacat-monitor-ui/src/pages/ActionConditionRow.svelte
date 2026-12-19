<script lang="ts">
  import { errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { label, searchHostGroups, searchHosts, SEVERITIES } from '../lib/zabbix';
  import type { Names } from '../app/names.svelte.ts';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import RemoteSelect from '@tamacat/svelte-ui/RemoteSelect.svelte';
  import { CONDITION, CONDITION_OPERATORS, newCondition, type ActionCondition } from './action-api.ts';

  let { serverId, value = $bindable(), n, names, onremove }: {
    serverId: number;
    value: ActionCondition;
    /** position, for the names of the fields */
    n: number;
    names: { groups: Names; hosts: Names };
    onremove: () => void;
  } = $props();

  const remote = $derived(value.type === CONDITION.group ? { names: names.groups, search: searchHostGroups(serverId) }
    : value.type === CONDITION.host ? { names: names.hosts, search: searchHosts(serverId) } : null);
</script>

<div class="line">
  <div class="fields">
    <select aria-label="{t('field.type')} {n}" value={value.type} onchange={(e) => (value = newCondition(Number(e.currentTarget.value)))}>
      {#each Object.values(CONDITION) as x (x)}<option value={x}>{label('conditionType', x)}</option>{/each}
    </select>
    {#if value.type === CONDITION.tagValue}<input type="text" bind:value={value.value2} placeholder={t('actionForm.tagName')} aria-label="{t('actionForm.tagName')} {n}" />{/if}
    <select aria-label="{t('field.operator')} {n}" bind:value={value.operator}>
      {#each CONDITION_OPERATORS[value.type] ?? [] as x (x)}<option value={x}>{label('operator', x)}</option>{/each}
    </select>
    {#if remote}
      <RemoteSelect label="{label('conditionType', value.type)} {n}" placeholder={t('select.searchToChoose')} {errorText} search={remote.search}
        value={value.value ? remote.names.choice(value.value) : null} onchange={(c) => { if (c) { remote.names.add(c); value.value = c.value; } }} />
    {:else if value.type === CONDITION.severity}
      <select aria-label="{t('field.value')} {n}" bind:value={value.value}>
        <option value="" disabled></option>
        {#each SEVERITIES as s (s)}<option value={String(s)}>{label('severity', s)}</option>{/each}
      </select>
    {:else}
      <input type="text" bind:value={value.value} placeholder={t('field.value')} aria-label="{t('field.value')} {n}" />
    {/if}
  </div>
  <button type="button" class="ghost icon" aria-label="{t('action.remove')} {n}" onclick={onremove}><Icon name="close" /></button>
</div>

<style>
  .line {
    display: flex;
    align-items: flex-start;
    gap: 8px;
    width: 100%;
  }
  .fields {
    display: flex;
    flex: 1;
    flex-wrap: wrap;
    gap: 8px;
    min-width: 0;
  }
  select,
  input {
    flex: 0 1 180px;
    min-width: 0;
  }
  @media (max-width: 600px) {
    .line {
      padding-bottom: 8px;
      border-bottom: 1px solid var(--border);
    }
    select,
    input {
      flex: 1 1 40%;
    }
  }
</style>
