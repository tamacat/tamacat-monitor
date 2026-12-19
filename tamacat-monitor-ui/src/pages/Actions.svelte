<script lang="ts">
  import ActionDetail from './ActionDetail.svelte';
  import ActionList from './ActionList.svelte';

  const params = new URLSearchParams(window.location.search);
  const [server, id] = [Number(params.get('server')), Number(params.get('id'))];
</script>

{#if server && id}<ActionDetail serverId={server} actionId={id} />{:else}<ActionList />{/if}
