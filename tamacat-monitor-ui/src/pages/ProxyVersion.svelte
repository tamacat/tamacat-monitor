<script lang="ts">
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import { versionText, versionTone, type Proxy } from './proxy-api.ts';

  let { p }: { p: Proxy } = $props();
  const tone = $derived(versionTone(p));
</script>

{#if tone}<Status {tone}>{versionText(p)}</Status>{:else}{versionText(p) || '-'}{/if}
