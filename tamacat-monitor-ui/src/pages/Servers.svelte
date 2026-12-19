<script lang="ts">
  import ServerDetail from './ServerDetail.svelte';
  import ServerList from './ServerList.svelte';

  const id = Number(new URLSearchParams(window.location.search).get('id'));
</script>

{#if id}<ServerDetail serverId={id} />{:else}<ServerList />{/if}
