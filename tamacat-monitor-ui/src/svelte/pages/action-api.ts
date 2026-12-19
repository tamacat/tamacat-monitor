import { t } from '../../lib/boot';
import { label } from '../../lib/zabbix';

export interface Action {
  actionId: number;
  name: string;
  eventSource: number;
  status: number;
  escPeriod: string;
  conditionCount: number;
  operationCount: number;
}

export interface ActionDetail {
  action: Action;
  evalType: number;
  formula: string;
  conditions: { conditionType: number; operator: number; value: string; value2: string; valueName: string | null }[];
  operations: {
    operationType: number;
    recovery: number;
    stepFrom: number;
    stepTo: number;
    escPeriod: string;
    mediaType: string | null;
    userGroups: string[];
    users: string[];
    subject: string | null;
  }[];
}

/** The event source whose actions can be changed here. */
export const TRIGGER = 0;

export const statusText = (a: Action): string => t(a.status === 0 ? 'status.enabled' : 'status.disabled');

export function conditionValue(c: ActionDetail['conditions'][number]): string {
  if (c.valueName) return c.valueName;
  if (c.conditionType === 4) return label('severity', c.value);
  return c.value2 ? `${c.value2}: ${c.value}` : c.value;
}

// ---- the definition of an action that is written (ActionJson) ----

export interface ActionCondition {
  type: number;
  operator: number;
  value: string;
  value2: string;
}

export interface ActionOperation {
  type: number;
  /** null: the field is empty */
  stepFrom: number | null;
  stepTo: number | null;
  escPeriod: string;
  message: {
    defaultMessage: boolean;
    subject: string;
    message: string;
    /** null: all media types */
    mediaTypeId: number | null;
    userGroupIds: number[];
    userIds: number[];
  };
}

export interface ActionInput {
  name: string;
  status: number;
  escPeriod: string;
  pauseSuppressed: boolean;
  notifyIfCanceled: boolean;
  pauseSymptoms: boolean;
  evalType: number;
  conditions: ActionCondition[];
  operations: ActionOperation[];
  recoveryOperations: ActionOperation[];
  updateOperations: ActionOperation[];
}

/** Send message, and "notify all involved" of recovery and update operations. */
export const SEND = 0;
export const NOTIFY_ALL = { operations: null, recoveryOperations: 11, updateOperations: 12 } as const;
export type Phase = keyof typeof NOTIFY_ALL;

export const CONDITION = { group: 0, host: 1, severity: 4, tag: 25, tagValue: 26 } as const;
/** Condition types and their operators (ActionWriter). */
export const CONDITION_OPERATORS: Record<number, number[]> = { 0: [0, 1], 1: [0, 1], 4: [0, 1, 5, 6], 25: [0, 1, 2, 3], 26: [0, 1, 2, 3] };

export const emptyAction = (): ActionInput => ({
  name: '', status: 0, escPeriod: '1h', pauseSuppressed: true, notifyIfCanceled: true, pauseSymptoms: true, evalType: 0,
  conditions: [], operations: [], recoveryOperations: [], updateOperations: [],
});

export const newCondition = (type: number = CONDITION.group): ActionCondition => ({ type, operator: 0, value: '', value2: '' });

export const newOperation = (): ActionOperation => ({
  type: SEND, stepFrom: 1, stepTo: 1, escPeriod: '0',
  message: { defaultMessage: true, subject: '', message: '', mediaTypeId: null, userGroupIds: [], userIds: [] },
});

/** Every step is filled in (an empty one would be taken for its default). */
export const complete = (a: ActionInput): boolean => a.operations.every((o) => o.stepFrom !== null && o.stepTo !== null);

/** A dialog that changes actions, shared by the list and the detail page. */
export type ActionChange =
  | { kind: 'create' }
  | { kind: 'edit'; actionId: number; input: ActionInput }
  | { kind: 'delete'; action: Action };
