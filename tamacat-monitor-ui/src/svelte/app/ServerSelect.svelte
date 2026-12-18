<script lang="ts">
  import { t } from '../../lib/boot';
  import type { ServerRef } from '../../lib/zabbix';

  /** Exactly one server; the user chooses it, none is preselected. */
  let { servers, value, onchange }: { servers: ServerRef[]; value: number | null; onchange: (id: number) => void } = $props();
</script>

<select aria-label={t('field.server')} value={value === null ? '' : String(value)} onchange={(e) => onchange(Number(e.currentTarget.value))}>
  <option value="" disabled>{t(servers.length === 0 ? 'filter.noServer' : 'filter.chooseServer')}</option>
  {#each servers as s (s.serverId)}<option value={String(s.serverId)}>{s.name} (Zabbix {s.zabbixVersion})</option>{/each}
</select>
