<script lang="ts">
  import { untrack } from 'svelte';
  import { api, errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import FormAlert from '../app/FormAlert.svelte';
  import GroupScopes from '../app/GroupScopes.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import { ZABBIX, ZABBIX_HOSTGROUP, type SourceType, type TenantDetail, type TenantScope } from './tenant-api.ts';

  /** The host groups a tenant sees. */
  let { detail, onclose, ondone }: { detail: TenantDetail; onclose: () => void; ondone: () => void } = $props();

  const isGroup = (s: TenantScope) => s.sourceType === ZABBIX && s.scopeType === ZABBIX_HOSTGROUP;
  // ranges of other types cannot be edited here: kept as they are
  const others = untrack(() => detail.scopes.filter((s) => !isGroup(s)));
  let rows = $state(untrack(() => detail.scopes.filter(isGroup).map((s) => ({
    serverId: s.sourceId, serverName: s.sourceName ?? t('tenant.sourceGone', { id: s.sourceId }), groupId: s.refId, groupName: s.refName, includeSubgroups: s.includeSubgroups,
  }))));
  let servers = $state.raw<{ id: number; name: string }[]>([]);
  let error = $state('');

  api.get<SourceType[]>('/api/tenants/sources')
    .then((r) => (servers = (r.find((s) => s.sourceType === ZABBIX)?.sources ?? []).map((s) => ({ id: s.sourceId, name: s.name }))))
    .catch((e) => (error = errorText(e)));

  async function save() {
    error = '';
    const groups = rows.map((r) => ({ sourceType: ZABBIX, sourceId: r.serverId, scopeType: ZABBIX_HOSTGROUP, refId: r.groupId, includeSubgroups: r.includeSubgroups }));
    try {
      await api.put(`/api/tenants/${detail.tenant.tenantId}/scopes`, {
        scopes: [...groups, ...others.map(({ sourceType, sourceId, scopeType, refId, includeSubgroups }) => ({ sourceType, sourceId, scopeType, refId, includeSubgroups }))],
      });
    } catch (e) {
      error = errorText(e);
      return;
    }
    ondone();
  }
</script>

<Modal title={t('tenant.scopesTitle', { name: detail.tenant.name })} wide {onclose} onconfirm={save}>
  <FormAlert text={error} />
  <span class="muted">{t('tenant.scopesHelp')}</span>
  <GroupScopes bind:rows {servers} empty={t('tenant.noScopes')} />
</Modal>
