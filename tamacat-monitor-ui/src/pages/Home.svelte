<script lang="ts">
  import { boot, formatDateTime, hasRole, t, url } from '../lib/boot';
  import { SEVERITIES } from '../lib/zabbix';
  import { Polled } from '../app/polled.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import Severity from '../app/Severity.svelte';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { ServerCard, Summary } from './dashboard-api.ts';
  import Figures from './Figures.svelte';
  import ServerState from './ServerState.svelte';

  const overview = new Polled<{ servers: ServerCard[]; totals: Summary; generatedAt: string }>('/api/dashboard');
  const data = $derived(overview.data);
  const scoped = !hasRole('SYSTEM_ADMIN') && !hasRole('SERVER_ADMIN');
</script>

<Shell active="/" title={t('home.welcome', { name: boot.user?.displayName ?? '' })} path={[]}>
  {#snippet description()}
    {#if scoped}{t('dashboard.scopedHelp')}{/if}
    {#if data}{t('dashboard.updated', { time: formatDateTime(data.generatedAt) })}{/if}
  {/snippet}
  {#snippet actions()}
    <label class="check"><input type="checkbox" bind:checked={overview.auto} />{t('dashboard.autoRefresh')}</label>
    <ReloadButton loading={overview.loading} onclick={() => void overview.load()} />
  {/snippet}
  {#if overview.error}<Alert tone="bad">{overview.error}</Alert>{/if}
  {#if data}
    <Section title={t('dashboard.total')}><Figures s={data.totals} /></Section>
    <h2>{t('dashboard.servers')} <span class="muted">{data.servers.length}</span></h2>
    {#if data.servers.length === 0}
      <p class="muted">{#if hasRole('SYSTEM_ADMIN')}<a href={url('/servers')}>{t('dashboard.noServerAdmin')}</a>{:else}{t('dashboard.noServer')}{/if}</p>
    {/if}
    <div class="cards">
      {#each data.servers as c (c.serverId)}
        <article class="card">
          <div class="row spread">
            <h3><a href={url(`/server?id=${c.serverId}`)}>{c.name}</a></h3>
            <span class="muted small">Zabbix {c.zabbixVersion ?? '-'}</span>
          </div>
          <ServerState {c} />
          {#if c.summary}
            {@const s = c.summary}
            <div class="row">
              {#each SEVERITIES.toReversed().filter((v) => s.problemsBySeverity[v] > 0) as v (v)}<Severity value={v} count={s.problemsBySeverity[v]} />
              {:else}<Status tone="ok">{t('dashboard.noProblem')}</Status>{/each}
            </div>
            <dl>
              <dt>{t('nav.hosts')}</dt><dd>{t('dashboard.hostsLine', { monitored: s.hostsMonitored, unavailable: s.hostsUnavailable, disabled: s.hostsDisabled })}</dd>
              <dt>{t('nav.items')}</dt><dd>{t('dashboard.itemsLine', { enabled: s.itemsEnabled, unsupported: s.itemsUnsupported })}</dd>
            </dl>
          {/if}
        </article>
      {/each}
    </div>
  {:else if !overview.error}<Spinner />{/if}
</Shell>

<style>
  .cards {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(min(320px, 100%), 1fr));
    gap: 12px;
  }
  article {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding: 12px 16px;
  }
  h3 {
    font-size: var(--fs-l);
    overflow-wrap: anywhere;
  }
  h3 a:not(:hover) {
    text-decoration: none;
  }
  dl {
    display: grid;
    grid-template-columns: auto 1fr;
    gap: 2px 12px;
    margin: 0;
    font-size: var(--fs-s);
  }
  dt {
    color: var(--fg-3);
  }
  dd,
  p {
    margin: 0;
  }
</style>
