<script lang="ts">
  import { errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { label, searchRecipients } from '../lib/zabbix';
  import type { Names } from '../app/names.svelte.ts';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import RemoteMultiSelect from '@tamacat/svelte-ui/RemoteMultiSelect.svelte';
  import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';
  import { NOTIFY_ALL, SEND, type ActionOperation, type Phase } from './action-api.ts';

  let { serverId, phase, value = $bindable(), n, names, media, onremove }: {
    serverId: number;
    phase: Phase;
    value: ActionOperation;
    n: number;
    names: { userGroups: Names; users: Names };
    media: { id: number; name: string }[];
    onremove: () => void;
  } = $props();

  const all = $derived(NOTIFY_ALL[phase]);
  const m = $derived(value.message);

  /** The ids of the chosen ones, whose names are kept. */
  function ids(from: Names, chosen: Choice[]): number[] {
    chosen.forEach((c) => from.add(c));
    return chosen.map((c) => Number(c.value));
  }
</script>

<div class="operation" role="group" aria-label="{label('operationType', value.type)} {n}">
  <div class="row spread">
    {#if all === null}<b>{label('operationType', value.type)}</b>{:else}
      <select bind:value={value.type} aria-label="{t('field.type')} {n}">{#each [SEND, all] as x (x)}<option value={x}>{label('operationType', x)}</option>{/each}</select>
    {/if}
    <button type="button" class="ghost icon" aria-label="{t('action.remove')} {n}" onclick={onremove}><Icon name="close" /></button>
  </div>
  {#if phase === 'operations'}
    <div class="grid-3">
      <Field label={t('actionForm.stepFrom')}><input type="number" min="1" bind:value={value.stepFrom} /></Field>
      <Field label={t('actionForm.stepTo')} help={t('actionForm.stepToHelp')}><input type="number" min="0" bind:value={value.stepTo} /></Field>
      <Field label={t('actionForm.stepDuration')} help={t('actionForm.stepDurationHelp')}><input type="text" bind:value={value.escPeriod} /></Field>
    </div>
  {/if}
  {#if value.type === SEND}
    <Field group label={t('actionForm.userGroups')}>
      <RemoteMultiSelect label={t('actionForm.userGroups')} placeholder={t('select.searchToChoose')} {errorText} search={searchRecipients(serverId, 'user-groups')}
        values={m.userGroupIds.map((id) => names.userGroups.choice(id))} onchange={(v) => (m.userGroupIds = ids(names.userGroups, v))} />
    </Field>
    <Field group label={t('actionForm.users')}>
      <RemoteMultiSelect label={t('actionForm.users')} placeholder={t('select.searchToChoose')} {errorText} search={searchRecipients(serverId, 'users')}
        values={m.userIds.map((id) => names.users.choice(id))} onchange={(v) => (m.userIds = ids(names.users, v))} />
    </Field>
    <Field label={t('field.mediaType')}>
      <select bind:value={m.mediaTypeId}>
        <option value={null}>{t('action.allMedia')}</option>
        {#each media as x (x.id)}<option value={x.id}>{x.name}</option>{/each}
        {#if m.mediaTypeId !== null && !media.some((x) => x.id === m.mediaTypeId)}<option value={m.mediaTypeId}>#{m.mediaTypeId}</option>{/if}
      </select>
    </Field>
  {/if}
  <label class="check"><input type="checkbox" bind:checked={m.defaultMessage} />{t('actionForm.defaultMessage')}</label>
  {#if !m.defaultMessage}
    <Field label={t('field.subject')}><input type="text" bind:value={m.subject} /></Field>
    <Field label={t('actionForm.message')}><textarea rows="3" bind:value={m.message}></textarea></Field>
  {/if}
</div>

<style>
  .operation {
    display: flex;
    flex-direction: column;
    gap: 10px;
    width: 100%;
    padding: 10px 12px;
    border: 1px solid var(--border);
    border-radius: var(--radius);
  }
</style>
