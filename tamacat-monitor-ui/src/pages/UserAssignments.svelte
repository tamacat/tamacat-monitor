<script lang="ts">
  import { untrack } from 'svelte';
  import { api, errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import type { UserDetail, ZabbixServer } from '../lib/types';
  import FormAlert from '../app/FormAlert.svelte';
  import GroupScopes from '../app/GroupScopes.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import MultiSelect from '@tamacat/svelte-ui/MultiSelect.svelte';

  /** Servers a server administrator manages, and host groups operators and viewers may see. */
  let { detail, servers, onclose, ondone }: { detail: UserDetail; servers: ZabbixServer[]; onclose: () => void; ondone: () => void } = $props();

  const user = $derived(detail.user);
  let serverIds = $state.raw(untrack(() => detail.serverIds));
  let scopes = $state(untrack(() => detail.scopes.map((s) => ({
    serverId: s.serverId,
    serverName: servers.find((x) => x.serverId === s.serverId)?.name ?? `#${s.serverId}`,
    groupId: String(s.hostgroupId),
    groupName: s.hostgroupName,
    includeSubgroups: s.includeSubgroups,
  }))));
  let error = $state('');

  async function save() {
    error = '';
    try {
      await api.put(`/api/users/${user.userId}/assignments`, {
        serverIds,
        scopes: scopes.map((s) => ({ serverId: s.serverId, hostgroupId: Number(s.groupId), hostgroupName: s.groupName, includeSubgroups: s.includeSubgroups })),
      });
    } catch (e) {
      error = errorText(e);
      return;
    }
    ondone();
  }
</script>

<Modal title={t('user.assignments', { name: user.loginId })} wide {onclose} onconfirm={save}>
  <FormAlert text={error} />
  {#if user.roles.includes('SYSTEM_ADMIN')}<Alert>{t('user.assignments.adminAll')}</Alert>{/if}
  {#if user.roles.includes('SERVER_ADMIN')}
    <Field group label={t('user.assignments.servers')} help={t('user.assignments.serversHelp')}>
      <MultiSelect label={t('user.assignments.servers')} placeholder={t('user.assignments.chooseServers')} empty={t('server.empty')}
        options={servers.map((s) => ({ value: String(s.serverId), label: s.name, description: s.zabbixVersion ?? undefined }))}
        values={serverIds.map(String)} onchange={(v) => (serverIds = v.map(Number))} />
    </Field>
  {/if}
  <h3>{t('user.assignments.groups')}</h3>
  <span class="muted small">{t('user.assignments.groupsHelp')}</span>
  <!-- host groups are searched on the server: only servers that answer -->
  <GroupScopes bind:rows={scopes} empty={t('user.assignments.noGroups')} servers={servers.filter((s) => s.enabled && s.lastStatus === 'OK').map((s) => ({ id: s.serverId, name: s.name }))} />
</Modal>
