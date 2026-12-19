<script lang="ts">
  import { t } from '../lib/boot';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';

  let { loading, onclick }: { loading: boolean; onclick: () => void } = $props();
</script>

<button type="button" disabled={loading} {onclick}>{#if loading}<Spinner />{:else}<Icon name="refresh" />{/if}{t('action.reload')}</button>
