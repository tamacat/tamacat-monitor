<script lang="ts">
  import TenantDetail from './TenantDetail.svelte';
  import TenantList from './TenantList.svelte';

  const id = Number(new URLSearchParams(window.location.search).get('id'));
</script>

{#if id}<TenantDetail tenantId={id} />{:else}<TenantList />{/if}
