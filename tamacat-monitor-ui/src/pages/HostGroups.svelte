<script lang="ts">
  import HostGroupDetail from './HostGroupDetail.svelte';
  import HostGroupList from './HostGroupList.svelte';

  const params = new URLSearchParams(window.location.search);
  const [server, id] = [Number(params.get('server')), Number(params.get('id'))];
</script>

{#if server && id}<HostGroupDetail serverId={server} groupId={id} />{:else}<HostGroupList />{/if}
