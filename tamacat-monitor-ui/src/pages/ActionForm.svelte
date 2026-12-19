<script lang="ts">
  import { untrack } from 'svelte';
  import { api, errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { label, resolveHostGroups, resolveHosts, resolveRecipients } from '../lib/zabbix';
  import { Names } from '../app/names.svelte.ts';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import { CONDITION, newCondition, newOperation, type ActionInput, type Phase } from './action-api.ts';
  import ActionConditionRow from './ActionConditionRow.svelte';
  import ActionOperationForm from './ActionOperationForm.svelte';

  /** Fields of a trigger action. {@code symptoms}: the server knows symptom problems (Zabbix 7.0 and later). */
  let { serverId, value = $bindable(), symptoms }: { serverId: number; value: ActionInput; symptoms: boolean } = $props();

  const PHASES: [Phase, string][] = [['operations', 'action.operations'], ['recoveryOperations', 'actionForm.recoveryOperations'], ['updateOperations', 'actionForm.updateOperations']];

  // hosts, host groups and recipients can be many: they are searched, and only the chosen ones are read by id
  const names = untrack(() => {
    const ids = (type: number) => value.conditions.filter((c) => c.type === type).map((c) => c.value);
    const messages = PHASES.flatMap(([p]) => value[p]).map((o) => o.message);
    return {
      groups: new Names(resolveHostGroups(serverId), ids(CONDITION.group)),
      hosts: new Names(resolveHosts(serverId), ids(CONDITION.host)),
      userGroups: new Names(resolveRecipients(serverId, 'user-groups'), messages.flatMap((m) => m.userGroupIds)),
      users: new Names(resolveRecipients(serverId, 'users'), messages.flatMap((m) => m.userIds)),
    };
  });

  let media = $state.raw<{ id: number; name: string }[]>([]);
  let error = $state('');
  untrack(() => api.get<{ mediaTypes: typeof media }>(`/api/zabbix/servers/${serverId}/action-choices`))
    .then((r) => (media = r.mediaTypes))
    .catch((e) => (error = errorText(e)));
</script>

{#if error}<Alert tone="bad">{error}</Alert>{/if}
<div class="grid-2">
  <Field label={t('field.name')}><input type="text" bind:value={value.name} /></Field>
  <Field label={t('field.escPeriod')} help={t('actionForm.escPeriodHelp')}><input type="text" bind:value={value.escPeriod} /></Field>
</div>
<div class="checks">
  <label class="check"><input type="checkbox" bind:checked={() => value.status === 0, (v) => (value.status = v ? 0 : 1)} />{t('status.enabled')}</label>
  <label class="check"><input type="checkbox" bind:checked={value.pauseSuppressed} />{t('actionForm.pauseSuppressed')}</label>
  {#if symptoms}<label class="check"><input type="checkbox" bind:checked={value.pauseSymptoms} />{t('actionForm.pauseSymptoms')}</label>{/if}
  <label class="check"><input type="checkbox" bind:checked={value.notifyIfCanceled} />{t('actionForm.notifyIfCanceled')}</label>
</div>

<section aria-label={t('action.conditions')}>
  <div class="row spread">
    <h3>{t('action.conditions')}</h3>
    {#if value.conditions.length > 1}
      <select bind:value={value.evalType} aria-label={t('field.calculation')}>{#each [0, 1, 2] as x (x)}<option value={x}>{label('evalType', x)}</option>{/each}</select>
    {/if}
  </div>
  {#each value.conditions, i}
    <ActionConditionRow {serverId} bind:value={value.conditions[i]} n={i + 1} {names} onremove={() => value.conditions.splice(i, 1)} />
  {:else}<span class="muted">{t('actionForm.noConditions')}</span>{/each}
  <button type="button" onclick={() => value.conditions.push(newCondition())}>{t('action.add')}</button>
</section>

{#each PHASES as [phase, title] (phase)}
  <section aria-label={t(title)}>
    <h3>{t(title)}</h3>
    {#each value[phase], i}
      <ActionOperationForm {serverId} {phase} bind:value={value[phase][i]} n={i + 1} {names} {media} onremove={() => value[phase].splice(i, 1)} />
    {:else}<span class="muted">{t('actionForm.noOperations')}</span>{/each}
    <button type="button" onclick={() => value[phase].push(newOperation())}>{t('action.add')}</button>
  </section>
{/each}

<style>
  .checks,
  section {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }
  .checks {
    gap: 4px;
  }
  section {
    padding-top: 12px;
    border-top: 1px solid var(--border);
  }
  section > .row {
    width: 100%;
  }
</style>
