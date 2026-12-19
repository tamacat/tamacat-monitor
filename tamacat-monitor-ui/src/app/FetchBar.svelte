<script lang="ts">
  import type { Snippet } from 'svelte';
  import { t } from '../lib/boot';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';

  /** Conditions of the rows read from the Zabbix servers, with the button that reads them. */
  let { loading, disabled = false, onfetch, children }: { loading: boolean; disabled?: boolean; onfetch: () => void; children: Snippet } = $props();
</script>

<form class="row" onsubmit={(e) => { e.preventDefault(); onfetch(); }}>
  {@render children()}
  <button type="submit" class="primary" disabled={loading || disabled}>{#if loading}<Spinner />{:else}<Icon name="refresh" />{/if}{t('table.fetch')}</button>
</form>
