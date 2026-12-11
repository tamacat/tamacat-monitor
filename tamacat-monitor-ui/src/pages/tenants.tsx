import { useEffect, useState } from 'react';
import Alert from '@cloudscape-design/components/alert';
import Box from '@cloudscape-design/components/box';
import Button from '@cloudscape-design/components/button';
import Checkbox from '@cloudscape-design/components/checkbox';
import ColumnLayout from '@cloudscape-design/components/column-layout';
import Container from '@cloudscape-design/components/container';
import Form from '@cloudscape-design/components/form';
import FormField from '@cloudscape-design/components/form-field';
import Header from '@cloudscape-design/components/header';
import Input from '@cloudscape-design/components/input';
import KeyValuePairs from '@cloudscape-design/components/key-value-pairs';
import Link from '@cloudscape-design/components/link';
import Modal from '@cloudscape-design/components/modal';
import Multiselect from '@cloudscape-design/components/multiselect';
import Select from '@cloudscape-design/components/select';
import SpaceBetween from '@cloudscape-design/components/space-between';
import Spinner from '@cloudscape-design/components/spinner';
import StatusIndicator from '@cloudscape-design/components/status-indicator';
import Table from '@cloudscape-design/components/table';
import Tabs from '@cloudscape-design/components/tabs';
import Textarea from '@cloudscape-design/components/textarea';

import { ActionsMenu, DataTable } from '../components/DataTable';
import { ServerErrors } from '../components/ServerFilter';
import { api, errorText, fieldError } from '../lib/api';
import { formatDateTime, t, url } from '../lib/boot';
import { mount } from '../lib/mount';
import type { HostGroup } from '../lib/types';
import { duration, failedServers, flatten, hostHref, query, severityLabel, severityStatus, truncatedServers, type MultiResult, type WithServer } from '../lib/zabbix';
import { flashNextPage, Shell, useFlash } from '../shell/Shell';

type TenantStatus = 'ACTIVE' | 'SUSPENDED';

interface Tenant {
  tenantId: number;
  code: string;
  name: string;
  description: string | null;
  status: TenantStatus;
  contactName: string | null;
  contactEmail: string | null;
  scopeCount: number;
  createdAt: string;
  updatedAt: string;
}

interface TenantScope {
  sourceType: string;
  sourceId: number;
  /** null when the source was deleted */
  sourceName?: string | null;
  scopeType: string;
  refId: string;
  refName: string;
  includeSubgroups: boolean;
}

interface TenantDetail {
  tenant: Tenant;
  scopes: TenantScope[];
}

interface SourceType {
  sourceType: string;
  scopeTypes: string[];
  sources: { sourceId: number; name: string }[];
}

interface TenantHost {
  hostId: number;
  host: string;
  name: string;
  status: number;
  maintenance: boolean;
  groups: string[];
}

interface TenantProblem {
  eventId: number;
  name: string;
  severity: number;
  clock: string;
  acknowledged: boolean;
  hosts: string[];
}

const ZABBIX = 'ZABBIX';
const ZABBIX_HOSTGROUP = 'ZABBIX_HOSTGROUP';
const LIMIT = 500;

const scopeKey = (s: TenantScope) => `${s.scopeType}:${s.sourceId}:${s.refId}`;

function TenantStatusView({ status }: { status: TenantStatus }) {
  return status === 'ACTIVE' ? (
    <StatusIndicator type="success">{t('tenant.status.ACTIVE')}</StatusIndicator>
  ) : (
    <StatusIndicator type="stopped">{t('tenant.status.SUSPENDED')}</StatusIndicator>
  );
}

// ---- create / edit ----

function TenantModal({ tenant, onClose, onSaved }: { tenant?: Tenant; onClose: () => void; onSaved: (t: Tenant) => void }) {
  const editing = tenant !== undefined;
  const [code, setCode] = useState(tenant?.code ?? '');
  const [name, setName] = useState(tenant?.name ?? '');
  const [description, setDescription] = useState(tenant?.description ?? '');
  const [status, setStatus] = useState<TenantStatus>(tenant?.status ?? 'ACTIVE');
  const [contactName, setContactName] = useState(tenant?.contactName ?? '');
  const [contactEmail, setContactEmail] = useState(tenant?.contactEmail ?? '');
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  const statusOptions = (['ACTIVE', 'SUSPENDED'] as const).map((s) => ({ value: s, label: t(`tenant.status.${s}`) }));

  const save = async () => {
    setError(null);
    setBusy(true);
    try {
      const body = { code, name, description: description || null, status, contactName: contactName || null, contactEmail: contactEmail || null };
      onSaved(editing ? await api.put<Tenant>(`/api/tenants/${tenant.tenantId}`, body) : await api.post<Tenant>('/api/tenants', body));
    } catch (e) {
      setError(e);
      setBusy(false);
    }
  };

  const fields = ['code', 'name', 'description', 'status', 'contactName', 'contactEmail'];
  const generalError = error !== null && !fields.some((k) => fieldError(error, k));

  return (
    <Modal
      visible
      size="medium"
      onDismiss={onClose}
      header={editing ? t('tenant.edit') : t('tenant.create')}
      footer={
        <Box float="right">
          <SpaceBetween direction="horizontal" size="xs">
            <Button variant="link" onClick={onClose}>
              {t('action.cancel')}
            </Button>
            <Button variant="primary" loading={busy} onClick={() => void save()}>
              {t('action.save')}
            </Button>
          </SpaceBetween>
        </Box>
      }
    >
      <Form>
        <SpaceBetween size="m">
          {generalError && <Alert type="error">{errorText(error)}</Alert>}
          <ColumnLayout columns={2}>
            <FormField label={t('tenant.code')} errorText={fieldError(error, 'code')} constraintText={editing ? undefined : t('tenant.codeRule')}>
              <Input value={code} onChange={(e) => setCode(e.detail.value)} disabled={editing} autoComplete="off" />
            </FormField>
            <FormField label={t('field.status')} description={t('tenant.statusHelp')}>
              <Select
                selectedOption={statusOptions.find((o) => o.value === status) ?? statusOptions[0]}
                options={statusOptions}
                onChange={(e) => setStatus((e.detail.selectedOption.value ?? 'ACTIVE') as TenantStatus)}
              />
            </FormField>
          </ColumnLayout>
          <FormField label={t('field.name')} errorText={fieldError(error, 'name')}>
            <Input value={name} onChange={(e) => setName(e.detail.value)} />
          </FormField>
          <FormField label={t('field.description')} errorText={fieldError(error, 'description')}>
            <Textarea value={description} onChange={(e) => setDescription(e.detail.value)} rows={3} />
          </FormField>
          <ColumnLayout columns={2}>
            <FormField label={t('tenant.contactName')} errorText={fieldError(error, 'contactName')}>
              <Input value={contactName} onChange={(e) => setContactName(e.detail.value)} />
            </FormField>
            <FormField label={t('tenant.contactEmail')} errorText={fieldError(error, 'contactEmail')}>
              <Input type="email" value={contactEmail} onChange={(e) => setContactEmail(e.detail.value)} />
            </FormField>
          </ColumnLayout>
        </SpaceBetween>
      </Form>
    </Modal>
  );
}

// ---- ranges ----

function ScopesModal({ tenant, initial, onClose, onDone }: { tenant: Tenant; initial: TenantScope[]; onClose: () => void; onDone: () => void }) {
  const [scopes, setScopes] = useState<TenantScope[]>(initial);
  const [sources, setSources] = useState<SourceType[]>([]);
  const [loading, setLoading] = useState(true);
  const [serverId, setServerId] = useState<number | null>(null);
  const [groups, setGroups] = useState<HostGroup[]>([]);
  const [groupsLoading, setGroupsLoading] = useState(false);
  const [groupsError, setGroupsError] = useState<string | null>(null);
  const [picked, setPicked] = useState<number[]>([]);
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    api.get<SourceType[]>('/api/tenants/sources')
      .then(setSources)
      .catch((e) => setError(e))
      .finally(() => setLoading(false));
  }, []);

  const zabbixServers = sources.find((s) => s.sourceType === ZABBIX)?.sources ?? [];
  const sourceName = (s: TenantScope) => s.sourceName ?? zabbixServers.find((x) => x.sourceId === s.sourceId)?.name ?? `#${s.sourceId}`;

  const loadGroups = async (id: number) => {
    setServerId(id);
    setGroups([]);
    setPicked([]);
    setGroupsError(null);
    setGroupsLoading(true);
    try {
      setGroups(await api.get<HostGroup[]>(`/api/servers/${id}/hostgroups?limit=1000`));
    } catch (e) {
      setGroupsError(errorText(e));
    } finally {
      setGroupsLoading(false);
    }
  };

  const add = () => {
    if (serverId === null) return;
    const name = zabbixServers.find((s) => s.sourceId === serverId)?.name ?? null;
    const added = groups
      .filter((g) => picked.includes(g.groupId))
      .map((g): TenantScope => ({ sourceType: ZABBIX, sourceId: serverId, sourceName: name, scopeType: ZABBIX_HOSTGROUP, refId: String(g.groupId), refName: g.name, includeSubgroups: false }))
      .filter((s) => !scopes.some((x) => scopeKey(x) === scopeKey(s)));
    setScopes([...scopes, ...added]);
    setPicked([]);
  };

  const save = async () => {
    setBusy(true);
    setError(null);
    try {
      await api.put(`/api/tenants/${tenant.tenantId}/scopes`, {
        scopes: scopes.map((s) => ({ sourceType: s.sourceType, sourceId: s.sourceId, scopeType: s.scopeType, refId: s.refId, includeSubgroups: s.includeSubgroups })),
      });
      onDone();
    } catch (e) {
      setError(e);
      setBusy(false);
    }
  };

  return (
    <Modal
      visible
      size="large"
      onDismiss={onClose}
      header={t('tenant.scopesTitle', { name: tenant.name })}
      footer={
        <Box float="right">
          <SpaceBetween direction="horizontal" size="xs">
            <Button variant="link" onClick={onClose}>
              {t('action.cancel')}
            </Button>
            <Button variant="primary" loading={busy} disabled={loading} onClick={() => void save()}>
              {t('action.save')}
            </Button>
          </SpaceBetween>
        </Box>
      }
    >
      <SpaceBetween size="l">
        {error !== null && <Alert type="error">{errorText(error)}</Alert>}
        <Box color="text-body-secondary">{t('tenant.scopesHelp')}</Box>
        <ColumnLayout columns={3}>
          <FormField label={t('field.server')}>
            <Select
              statusType={loading ? 'loading' : 'finished'}
              selectedOption={serverId === null ? null : { value: String(serverId), label: zabbixServers.find((s) => s.sourceId === serverId)?.name ?? String(serverId) }}
              options={zabbixServers.map((s) => ({ value: String(s.sourceId), label: s.name }))}
              onChange={(e) => void loadGroups(Number(e.detail.selectedOption.value))}
              placeholder={t('user.assignments.chooseServer')}
              empty={t('user.assignments.noServer')}
            />
          </FormField>
          <FormField label={t('field.hostGroups')} errorText={groupsError ?? undefined}>
            <Multiselect
              statusType={groupsLoading ? 'loading' : 'finished'}
              disabled={serverId === null}
              filteringType="auto"
              selectedOptions={groups.filter((g) => picked.includes(g.groupId)).map((g) => ({ value: String(g.groupId), label: g.name }))}
              options={groups.map((g) => ({ value: String(g.groupId), label: g.name }))}
              onChange={(e) => setPicked(e.detail.selectedOptions.map((o) => Number(o.value)))}
              placeholder={t('user.assignments.chooseGroups')}
              hideTokens
            />
          </FormField>
          <FormField label={' '}>
            <Button iconName="add-plus" disabled={picked.length === 0} onClick={add}>
              {t('action.add')}
            </Button>
          </FormField>
        </ColumnLayout>
        <Table
          variant="embedded"
          items={scopes}
          trackBy={scopeKey}
          empty={<Box color="text-body-secondary">{t('tenant.noScopes')}</Box>}
          // the remove button stays in view when the dialog is narrower than the table
          stickyColumns={{ first: 0, last: 1 }}
          wrapLines
          columnDefinitions={[
            { id: 'type', header: t('tenant.scopeType'), cell: (s) => t(`tenant.scopeType.${s.scopeType}`) },
            { id: 'source', header: t('field.server'), cell: sourceName },
            { id: 'ref', header: t('field.hostGroup'), cell: (s) => s.refName },
            {
              id: 'sub',
              header: t('field.includeSubgroups'),
              cell: (s) => (
                <Checkbox checked={s.includeSubgroups} onChange={(e) => setScopes(scopes.map((x) => (x === s ? { ...x, includeSubgroups: e.detail.checked } : x)))} />
              ),
            },
            {
              id: 'remove',
              header: '',
              cell: (s) => <Button variant="icon" iconName="remove" ariaLabel={t('action.remove')} onClick={() => setScopes(scopes.filter((x) => x !== s))} />,
            },
          ]}
        />
      </SpaceBetween>
    </Modal>
  );
}

// ---- what the tenant sees ----

function useTenantRows<T>(tenantId: number, path: string, active: boolean) {
  const [rows, setRows] = useState<WithServer<T>[]>([]);
  const [failed, setFailed] = useState<{ serverName: string; error: string }[]>([]);
  const [truncated, setTruncated] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    setLoading(true);
    setError(null);
    try {
      const r = await api.get<MultiResult<T>>(`/api/tenants/${tenantId}/${path}` + query({ limit: LIMIT }));
      setRows(flatten(r));
      setFailed(failedServers(r));
      setTruncated(truncatedServers(r, LIMIT));
      setLoaded(true);
    } catch (e) {
      setError(errorText(e));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (active && !loaded && !loading) void load();
  }, [active]);

  return { rows, failed, truncated, loading, error, reload: load };
}

function TenantHosts({ tenantId, active }: { tenantId: number; active: boolean }) {
  const r = useTenantRows<TenantHost>(tenantId, 'hosts', active);
  return (
    <SpaceBetween size="m">
      <ServerErrors failed={r.failed} truncated={r.truncated} limit={LIMIT} />
      {r.error && <Alert type="error">{r.error}</Alert>}
      <DataTable
        tableId="tenant-hosts"
        title={t('nav.hosts')}
        description={t('tenant.viewHelp')}
        items={r.rows}
        loading={r.loading}
        trackBy={(h) => `${h.serverId}:${h.hostId}`}
        actions={<Button iconName="refresh" ariaLabel={t('action.reload')} onClick={() => void r.reload()} />}
        empty={<Box textAlign="center" color="text-body-secondary">-</Box>}
        defaultSort={{ column: 'name' }}
        columns={[
          { id: 'name', header: t('field.name'), cell: (h) => <Link href={hostHref(h.serverId, h.hostId)}>{h.name}</Link>, filterValue: (h) => h.name, isRowHeader: true },
          { id: 'server', header: t('field.server'), cell: (h) => h.serverName, filterValue: (h) => h.serverName, enumerated: true },
          { id: 'status', header: t('field.status'), cell: (h) => t(`host.status.${h.status}`) + (h.maintenance ? ` ${t('host.maintenance')}` : ''), filterValue: (h) => t(`host.status.${h.status}`), enumerated: true },
          { id: 'groups', header: t('field.hostGroups'), cell: (h) => h.groups.join(', '), filterValue: (h) => h.groups.join(', ') },
        ]}
      />
    </SpaceBetween>
  );
}

function TenantProblems({ tenantId, active }: { tenantId: number; active: boolean }) {
  const r = useTenantRows<TenantProblem>(tenantId, 'problems', active);
  return (
    <SpaceBetween size="m">
      <ServerErrors failed={r.failed} truncated={r.truncated} limit={LIMIT} />
      {r.error && <Alert type="error">{r.error}</Alert>}
      <DataTable
        tableId="tenant-problems"
        title={t('nav.problems')}
        description={t('tenant.viewHelp')}
        items={r.rows}
        loading={r.loading}
        trackBy={(p) => `${p.serverId}:${p.eventId}`}
        actions={<Button iconName="refresh" ariaLabel={t('action.reload')} onClick={() => void r.reload()} />}
        empty={<Box textAlign="center" color="text-body-secondary">{t('problem.empty')}</Box>}
        defaultSort={{ column: 'severity', descending: true }}
        columns={[
          {
            id: 'severity',
            header: t('field.severity'),
            cell: (p) => <StatusIndicator type={severityStatus(p.severity)}>{severityLabel(p.severity)}</StatusIndicator>,
            filterValue: (p) => severityLabel(p.severity),
            sortValue: (p) => p.severity * 1e13 + new Date(p.clock).getTime() / 1e3,
            enumerated: true,
          },
          { id: 'name', header: t('field.problem'), cell: (p) => p.name, filterValue: (p) => p.name, isRowHeader: true },
          { id: 'hosts', header: t('field.host'), cell: (p) => p.hosts.join(', '), filterValue: (p) => p.hosts.join(', '), enumerated: true },
          { id: 'server', header: t('field.server'), cell: (p) => p.serverName, filterValue: (p) => p.serverName, enumerated: true },
          { id: 'duration', header: t('field.duration'), cell: (p) => duration(p.clock), sortValue: (p) => -new Date(p.clock).getTime() },
          { id: 'ack', header: t('field.acknowledged'), cell: (p) => (p.acknowledged ? t('common.yes') : t('common.no')), filterValue: (p) => (p.acknowledged ? t('common.yes') : t('common.no')), enumerated: true },
        ]}
      />
    </SpaceBetween>
  );
}

// ---- detail page ----

type ModalKind = 'edit' | 'scopes' | 'delete' | null;

function TenantDetailPage({ tenantId }: { tenantId: number }) {
  const [d, setD] = useState<TenantDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [modal, setModal] = useState<ModalKind>(null);
  const [tab, setTab] = useState('scopes');
  const [flash, push] = useFlash();

  const load = async () => {
    try {
      const r = await api.get<TenantDetail>(`/api/tenants/${tenantId}`);
      setD(r);
      document.title = `${r.tenant.name} - ${t('nav.tenants')}`;
    } catch (e) {
      setError(errorText(e));
    }
  };
  useEffect(() => {
    void load();
  }, [tenantId]);

  const tn = d?.tenant;
  return (
    <Shell active="/tenants" flash={flash} breadcrumbs={[{ text: t('nav.tenants'), href: '/tenants' }, { text: tn?.name ?? '...', href: `/tenants?id=${tenantId}` }]}>
      <SpaceBetween size="l">
        <Header
          variant="h1"
          description={tn?.code}
          actions={tn && (
            <ActionsMenu
              items={[
                { id: 'scopes', text: t('tenant.editScopes') },
                { id: 'delete', text: t('action.delete') },
              ]}
              onItemClick={(id) => setModal(id as ModalKind)}
              primary={<Button variant="primary" onClick={() => setModal('edit')}>{t('action.edit')}</Button>}
            />
          )}
        >
          {tn?.name ?? t('common.loading')}
        </Header>
        {error && <Box color="text-status-error">{error}</Box>}
        {!d && !error && <Spinner size="large" />}
        {d && tn && (
          <>
            <Container header={<Header variant="h2">{t('detail.overview')}</Header>}>
              <KeyValuePairs
                columns={4}
                items={[
                  { label: t('tenant.code'), value: tn.code },
                  { label: t('field.status'), value: <TenantStatusView status={tn.status} /> },
                  { label: t('tenant.contactName'), value: tn.contactName || '-' },
                  { label: t('tenant.contactEmail'), value: tn.contactEmail || '-' },
                  { label: t('field.description'), value: tn.description || '-' },
                  { label: t('tenant.updatedAt'), value: formatDateTime(tn.updatedAt) },
                ]}
              />
            </Container>
            <Tabs
              activeTabId={tab}
              onChange={(e) => setTab(e.detail.activeTabId)}
              tabs={[
                {
                  id: 'scopes',
                  label: `${t('tenant.scopes')} (${d.scopes.length})`,
                  content: (
                    <Table
                      header={<Header variant="h2" description={t('tenant.scopesHelp')} actions={<Button onClick={() => setModal('scopes')}>{t('action.edit')}</Button>}>{t('tenant.scopes')}</Header>}
                      items={d.scopes}
                      trackBy={scopeKey}
                      wrapLines
                      empty={<Box textAlign="center" color="text-body-secondary">{t('tenant.noScopes')}</Box>}
                      columnDefinitions={[
                        { id: 'type', header: t('tenant.scopeType'), cell: (s) => t(`tenant.scopeType.${s.scopeType}`) },
                        { id: 'source', header: t('field.server'), cell: (s) => s.sourceName ?? <StatusIndicator type="warning">{t('tenant.sourceGone', { id: s.sourceId })}</StatusIndicator> },
                        { id: 'ref', header: t('field.hostGroup'), cell: (s) => s.refName, isRowHeader: true },
                        { id: 'sub', header: t('field.includeSubgroups'), cell: (s) => (s.includeSubgroups ? t('common.yes') : t('common.no')) },
                      ]}
                    />
                  ),
                },
                { id: 'hosts', label: t('nav.hosts'), content: <TenantHosts tenantId={tenantId} active={tab === 'hosts'} /> },
                { id: 'problems', label: t('nav.problems'), content: <TenantProblems tenantId={tenantId} active={tab === 'problems'} /> },
              ]}
            />
          </>
        )}
      </SpaceBetween>
      {modal === 'edit' && tn && (
        <TenantModal
          tenant={tn}
          onClose={() => setModal(null)}
          onSaved={(saved) => {
            setModal(null);
            push('success', t('tenant.saved', { name: saved.name }));
            void load();
          }}
        />
      )}
      {modal === 'scopes' && tn && d && (
        <ScopesModal
          tenant={tn}
          initial={d.scopes}
          onClose={() => setModal(null)}
          onDone={() => {
            // the hosts / problems tabs reload with the new ranges
            flashNextPage('success', t('tenant.scopesSaved', { name: tn.name }));
            window.location.reload();
          }}
        />
      )}
      {modal === 'delete' && tn && (
        <Modal
          visible
          onDismiss={() => setModal(null)}
          header={t('tenant.deleteTitle')}
          footer={
            <Box float="right">
              <SpaceBetween direction="horizontal" size="xs">
                <Button variant="link" onClick={() => setModal(null)}>
                  {t('action.cancel')}
                </Button>
                <Button
                  variant="primary"
                  onClick={async () => {
                    try {
                      await api.del(`/api/tenants/${tn.tenantId}`);
                      flashNextPage('success', t('tenant.deleted', { name: tn.name }));
                      window.location.href = url('/tenants');
                    } catch (e) {
                      setModal(null);
                      push('error', errorText(e));
                    }
                  }}
                >
                  {t('action.delete')}
                </Button>
              </SpaceBetween>
            </Box>
          }
        >
          {t('tenant.deleteConfirm', { name: tn.name })}
        </Modal>
      )}
    </Shell>
  );
}

// ---- list page ----

function TenantsPage() {
  const [tenants, setTenants] = useState<Tenant[]>([]);
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);
  const [flash, push] = useFlash();

  const load = async () => {
    setLoading(true);
    try {
      setTenants(await api.get<Tenant[]>('/api/tenants'));
    } catch (e) {
      push('error', errorText(e));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load();
  }, []);

  return (
    <Shell active="/tenants" flash={flash} contentType="table" breadcrumbs={[{ text: t('nav.tenants'), href: '/tenants' }]}>
      <DataTable
        tableId="tenants"
        title={t('nav.tenants')}
        description={t('tenant.pageHelp')}
        items={tenants}
        loading={loading}
        trackBy="tenantId"
        actions={
          <SpaceBetween direction="horizontal" size="xs">
            <Button iconName="refresh" ariaLabel={t('action.reload')} onClick={() => void load()} />
            <Button variant="primary" onClick={() => setCreating(true)}>{t('tenant.create')}</Button>
          </SpaceBetween>
        }
        empty={<Box textAlign="center" color="text-body-secondary">{t('tenant.empty')}</Box>}
        defaultSort={{ column: 'code' }}
        columns={[
          { id: 'code', header: t('tenant.code'), cell: (x) => <Link href={url(`/tenants?id=${x.tenantId}`)}>{x.code}</Link>, filterValue: (x) => x.code, isRowHeader: true },
          { id: 'name', header: t('field.name'), cell: (x) => x.name, filterValue: (x) => x.name },
          { id: 'status', header: t('field.status'), cell: (x) => <TenantStatusView status={x.status} />, filterValue: (x) => t(`tenant.status.${x.status}`), enumerated: true },
          { id: 'scopes', header: t('tenant.scopes'), cell: (x) => x.scopeCount, sortValue: (x) => x.scopeCount },
          { id: 'contact', header: t('tenant.contactName'), cell: (x) => x.contactName ?? '', filterValue: (x) => x.contactName ?? '' },
          { id: 'updated', header: t('tenant.updatedAt'), cell: (x) => formatDateTime(x.updatedAt), sortValue: (x) => x.updatedAt },
        ]}
      />
      {creating && (
        <TenantModal
          onClose={() => setCreating(false)}
          onSaved={(x) => {
            // continue on the new tenant's page, where the ranges are set next
            flashNextPage('success', t('tenant.saved', { name: x.name }));
            window.location.href = url(`/tenants?id=${x.tenantId}`);
          }}
        />
      )}
    </Shell>
  );
}

const tenantId = new URLSearchParams(window.location.search).get('id');
mount(tenantId ? <TenantDetailPage tenantId={Number(tenantId)} /> : <TenantsPage />);
