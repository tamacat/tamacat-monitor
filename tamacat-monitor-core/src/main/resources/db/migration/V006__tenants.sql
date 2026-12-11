-- V006: tenants (P11). A tenant is a customer or an internal division; it is given ranges of
-- monitored resources (tenant_scopes). Portal users and tenant members come with the portal (P16).

create table tenants (
  tenant_id     bigint       not null auto_increment primary key,
  -- short identifier used in URLs, exports and the portal: lower case letters, digits and "-"
  code          varchar(50)  not null,
  name          varchar(200) not null,
  description   varchar(1000) null,
  -- ACTIVE or SUSPENDED
  status        varchar(20)  not null default 'ACTIVE',
  contact_name  varchar(200) null,
  contact_email varchar(254) null,
  created_at    datetime(3)  not null,
  updated_at    datetime(3)  not null,
  constraint uk_tenants_code unique (code),
  constraint uk_tenants_name unique (name)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_bin;

-- A range assigned to a tenant. Generic over the kind of source so that AWS accounts, Azure
-- subscriptions and tracker projects can be added without a schema change:
--   source_type  connector of the source: ZABBIX (later AWS, AZURE, TRACKER, ...)
--   source_id    the registered source of that connector (ZABBIX: zabbix_servers.server_id), 0 if none
--   scope_type   kind of range: ZABBIX_HOSTGROUP (later AWS_ACCOUNT, AZURE_SUBSCRIPTION, ...)
--   ref_id       id of the range in the source (ZABBIX_HOSTGROUP: hstgrp.groupid)
--   ref_name     name at the time of assignment, for display when the target is gone
-- No foreign key to the source tables (they differ per connector); the connector removes the rows
-- when a source is deleted.
create table tenant_scopes (
  scope_id          bigint       not null auto_increment primary key,
  tenant_id         bigint       not null,
  source_type       varchar(30)  not null,
  source_id         bigint       not null,
  scope_type        varchar(40)  not null,
  ref_id            varchar(255) not null,
  ref_name          varchar(255) not null,
  include_subgroups boolean      not null default false,
  created_at        datetime(3)  not null,
  constraint uk_tenant_scopes unique (tenant_id, scope_type, source_id, ref_id),
  constraint fk_tenant_scopes_tenant foreign key (tenant_id) references tenants (tenant_id) on delete cascade
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_bin;

create index ix_tenant_scopes_source on tenant_scopes (source_type, source_id);
