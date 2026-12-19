<script lang="ts">
  import { errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { isNumeric } from '../lib/values';
  import { label, searchHosts } from '../lib/zabbix';
  import TagEditor from '../app/TagEditor.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import RemoteSelect from '@tamacat/svelte-ui/RemoteSelect.svelte';
  import { TRAPPER, TYPES, VALUE_TYPES, type ItemInput } from './item-api.ts';

  /** Fields of an item. The host, key, type and type of information of an existing item are fixed. */
  let { serverId, value = $bindable(), editing = false }: { serverId: number | null; value: ItemInput; editing?: boolean } = $props();

  const numeric = $derived(isNumeric(value.valueType));
  const trapper = $derived(value.type === TRAPPER);
  // an existing item can have a type that cannot be created here
  const types = $derived(TYPES.includes(value.type) ? TYPES : [...TYPES, value.type]);
</script>

{#if !editing}
  <Field group label={t('field.host')}>
    <RemoteSelect label={t('field.host')} placeholder={t('select.searchToChoose')} disabled={serverId === null} {errorText} search={searchHosts(serverId ?? 0)} value={value.host} onchange={(h) => (value.host = h)} />
  </Field>
{/if}
<div class="grid-2">
  <Field label={t('field.name')}><input type="text" bind:value={value.name} /></Field>
  <Field label={t('field.key')} help={editing ? t('item.keyFixed') : undefined}><input type="text" bind:value={value.key} disabled={editing} /></Field>
</div>
<div class="grid-2">
  <Field label={t('field.type')}>
    <select bind:value={value.type} disabled={editing}>{#each types as x (x)}<option value={x}>{label('itemType', x)}</option>{/each}</select>
  </Field>
  <Field label={t('field.valueType')}>
    <select bind:value={value.valueType} disabled={editing}>{#each VALUE_TYPES as x (x)}<option value={x}>{label('valueType', x)}</option>{/each}</select>
  </Field>
</div>
<!-- what the type does not use is shown empty, but kept in case the type is changed back -->
<div class="grid-3">
  <Field label={t('field.interval')} help={t('item.delayHelp')}><input type="text" value={trapper ? '' : value.delay} disabled={trapper} oninput={(e) => (value.delay = e.currentTarget.value)} /></Field>
  <Field label={t('field.history')} help={t('item.historyHelp')}><input type="text" bind:value={value.history} /></Field>
  <Field label={t('field.trends')} help={t('item.trendsHelp')}><input type="text" value={numeric ? value.trends : '0'} disabled={!numeric} oninput={(e) => (value.trends = e.currentTarget.value)} /></Field>
  <Field label={t('field.units')}><input type="text" value={numeric ? value.units : ''} disabled={!numeric} oninput={(e) => (value.units = e.currentTarget.value)} /></Field>
</div>
<Field group label={t('field.status')}>
  <label class="check"><input type="checkbox" bind:checked={() => value.status === 0, (v) => (value.status = v ? 0 : 1)} />{t('item.status.0')}</label>
</Field>
<Field group label={t('field.tags')}><TagEditor bind:tags={value.tags} /></Field>
<Field label={t('field.description')}><textarea rows="2" bind:value={value.description}></textarea></Field>
