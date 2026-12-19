import { t } from '../../lib/boot';
import type { ZabbixServer } from '../../lib/types';

export const modeText = (s: ZabbixServer): string => t(s.writable ? 'server.writable' : 'server.readOnly');

/** Result of the last connection check. */
export const checkText = (s: ZabbixServer): string => t(`server.status.${s.lastStatus ?? 'unknown'}`);

/** Message after saving; the server is checked when it is saved. */
export const savedMessage = (s: ZabbixServer): string => t('server.saved', { name: s.name, status: checkText(s) });

export interface ServerInput {
  name: string;
  description: string;
  dbUrl: string;
  readUser: string;
  readPassword: string;
  writeUser: string;
  writePassword: string;
  clearWritePassword: boolean;
  readOnly: boolean;
  enabled: boolean;
}

/** Form values of a server; passwords are never sent to the browser, an empty one keeps the stored one. */
export const serverInput = (s?: ZabbixServer): ServerInput => ({
  name: s?.name ?? '',
  description: s?.description ?? '',
  dbUrl: s?.dbUrl ?? '',
  readUser: s?.readUser ?? '',
  readPassword: '',
  writeUser: s?.writeUser ?? '',
  writePassword: '',
  clearWritePassword: false,
  readOnly: s?.readOnly ?? true,
  enabled: s?.enabled ?? true,
});
