<script lang="ts">
  import Alert from '@tamacat/svelte-ui/Alert.svelte';

  /** The error of a dialog; scrolled into view, since the dialog can be longer than the window. */
  let { text }: { text: string } = $props();

  const reveal = (node: HTMLElement) => node.scrollIntoView({ block: 'nearest' });
</script>

{#if text}<div {@attach reveal}><Alert tone="bad">{text}</Alert></div>{/if}
