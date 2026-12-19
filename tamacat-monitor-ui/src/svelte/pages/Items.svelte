<script lang="ts">
  import ItemDetail from './ItemDetail.svelte';
  import ItemList from './ItemList.svelte';

  const params = new URLSearchParams(window.location.search);
  const [server, id] = [Number(params.get('server')), Number(params.get('id'))];
</script>

{#if server && id}<ItemDetail serverId={server} itemId={id} />{:else}<ItemList />{/if}
