<script lang="ts">
  import ProxyDetail from './ProxyDetail.svelte';
  import ProxyList from './ProxyList.svelte';

  const params = new URLSearchParams(window.location.search);
  const [server, id] = [Number(params.get('server')), Number(params.get('id'))];
</script>

{#if server && id}<ProxyDetail serverId={server} proxyId={id} />{:else}<ProxyList />{/if}
