<script lang="ts">
  import HostDetail from './HostDetail.svelte';
  import HostList from './HostList.svelte';

  const params = new URLSearchParams(window.location.search);
  const [server, id] = [Number(params.get('server')), Number(params.get('id'))];
</script>

{#if server && id}<HostDetail serverId={server} hostId={id} />{:else}<HostList />{/if}
