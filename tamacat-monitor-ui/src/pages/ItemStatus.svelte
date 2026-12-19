<script lang="ts">
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import { statusText, type Item } from './item-api.ts';

  let { item }: { item: Item } = $props();
</script>

<span title={item.error || undefined}><Status tone={item.status !== 0 ? 'off' : item.state === 1 ? 'bad' : 'ok'}>{statusText(item)}</Status></span>
