<script lang="ts">
  import { errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { searchHostGroups } from '../lib/zabbix';
  import TagEditor from '../app/TagEditor.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import RemoteMultiSelect from '@tamacat/svelte-ui/RemoteMultiSelect.svelte';
  import type { HostInput } from './host-api.ts';

  /** Fields of a host. Host groups are those the user may use on the server. */
  let { serverId, value = $bindable(), editing = false }: { serverId: number | null; value: HostInput; editing?: boolean } = $props();
</script>

<div class="grid-2">
  <Field label={t('field.hostName')} help={t(editing ? 'host.hostFixed' : 'host.hostRule')}><input type="text" bind:value={value.host} disabled={editing} /></Field>
  <Field label={t('field.visibleName')}><input type="text" bind:value={value.name} placeholder={value.host} /></Field>
</div>
<Field group label={t('field.hostGroups')} help={t('host.groupsHelp')}>
  <RemoteMultiSelect label={t('field.hostGroups')} placeholder={t('select.searchToChoose')} disabled={serverId === null} {errorText}
    search={searchHostGroups(serverId ?? 0)} values={value.groups} onchange={(v) => (value.groups = v)} />
</Field>
<div class="grid-3">
  <Field group label={t('field.connectTo')}>
    <div class="row choice">
      <label class="check"><input type="radio" name="connect" bind:group={value.useIp} value={true} />IP</label>
      <label class="check"><input type="radio" name="connect" bind:group={value.useIp} value={false} />DNS</label>
    </div>
  </Field>
  {#if value.useIp}
    <Field label={t('field.ip')} help={t('host.agentInterface')}><input type="text" bind:value={value.ip} /></Field>
  {:else}
    <Field label={t('field.dns')} help={t('host.agentInterface')}><input type="text" bind:value={value.dns} /></Field>
  {/if}
  <Field label={t('field.port')}><input type="text" inputmode="numeric" bind:value={value.port} /></Field>
</div>
<Field group label={t('field.status')}>
  <label class="check"><input type="checkbox" bind:checked={() => value.status === 0, (v) => (value.status = v ? 0 : 1)} />{t('host.status.0')}</label>
</Field>
<Field group label={t('field.tags')}><TagEditor bind:tags={value.tags} /></Field>
<Field label={t('field.description')}><textarea rows="2" bind:value={value.description}></textarea></Field>

<style>
  .choice {
    min-height: 2.2em;
  }
</style>
