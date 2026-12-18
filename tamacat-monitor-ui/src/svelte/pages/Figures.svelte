<script lang="ts">
  import { t, url } from '../../lib/boot';
  import { SEVERITIES } from '../../lib/zabbix';
  import Severity from '../app/Severity.svelte';
  import type { Summary } from './dashboard-api.ts';

  /** The main figures of one server or of all, and the open problems per severity, highest first. */
  let { s }: { s: Summary } = $props();

  const tiles = $derived([
    { label: 'dashboard.problems', value: s.problems, href: url('/problems') },
    { label: 'dashboard.unacknowledged', value: s.unacknowledged },
    { label: 'dashboard.hostsMonitored', value: s.hostsMonitored },
    { label: 'dashboard.hostsUnavailable', value: s.hostsUnavailable },
    { label: 'dashboard.itemsUnsupported', value: s.itemsUnsupported, note: t('dashboard.ofEnabled', { n: s.itemsEnabled }) },
  ]);
</script>

<dl class="tiles">
  {#each tiles as x (x.label)}
    <div>
      <dt>{t(x.label)}</dt>
      <dd>{#if x.href}<a href={x.href}>{x.value}</a>{:else}{x.value}{/if}</dd>
      {#if x.note}<dd class="note">{x.note}</dd>{/if}
    </div>
  {/each}
</dl>
<dl class="severities">
  {#each SEVERITIES.toReversed() as v (v)}
    <div class:none={!s.problemsBySeverity[v]}><dt><Severity value={v} /></dt><dd>{s.problemsBySeverity[v] ?? 0}</dd></div>
  {/each}
</dl>

<style>
  dl {
    display: grid;
    gap: 12px 24px;
    margin: 0;
  }
  .tiles {
    grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  }
  .severities {
    grid-template-columns: repeat(auto-fit, minmax(110px, 1fr));
    padding-top: 12px;
    border-top: 1px solid var(--border);
  }
  dt {
    font-size: var(--fs-s);
    color: var(--fg-3);
  }
  dd {
    margin: 0;
    font-size: var(--fs-l);
    font-weight: 650;
  }
  .tiles dd:not(.note) {
    font-size: 26px;
    line-height: 1.3;
  }
  .tiles a:not(:hover) {
    text-decoration: none;
  }
  .tiles .note {
    font-size: var(--fs-s);
    font-weight: normal;
    color: var(--fg-3);
  }
  /* no problem of this severity: nothing to draw the eye to */
  .none dt {
    filter: grayscale(1);
  }
  .none dd {
    font-weight: normal;
    color: var(--fg-3);
  }
</style>
