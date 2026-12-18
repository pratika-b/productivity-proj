/** Shapes returned by the productivity provenance endpoints (see ProductivityController / ScoreVerifier). */

export type ComponentKey = 'GOAL_ACHIEVEMENT' | 'TIMELINESS' | 'QUALITY' | 'WORKLOAD';

export interface ScoreRow {
  id:            number;
  userId:        number;
  periodStart:   string;
  periodEnd:     string;
  cycle?:        string;
  overall:       number;
  weightSetId:   number;
  computedAt:    string;
  ruleSetVersion?: number;
  ingestCutoff?:   string;
  inputsHash?:     string;
  resultHash?:     string;
}

export interface EventRecord {
  id:          number;
  type:        string;
  fileNumber:  string;
  employeeCode: string;
  targetEmployeeCode?: string;
  occurredAt:  string;
  ingestedAt:  string;
  workItemId?: number;
}

export interface TraceSource {
  type:    'EVENT' | 'WORK_ITEM' | 'TASK' | 'GOAL';
  id:      number;
  note?:   string;
  record?: Partial<EventRecord> & Record<string, unknown>;
}

export interface TraceComponent {
  value?:         number;
  appliedWeight:  number;
  sourceCount:    number;
  sources:        TraceSource[];
}

export interface Trace {
  score:      ScoreRow;
  formula:    string;
  components: Record<ComponentKey, TraceComponent>;
}

export interface Finding { code: string; detail: string }

export interface Verification {
  scoreId:         number;
  verdict:         'VERIFIED' | 'VERIFIED_STALE' | 'TAMPERED' | 'NOT_VERIFIABLE';
  tamperDetected:  boolean;
  staleEvents:     number;
  findings:        Finding[];
  storedOverall?:     number;
  recomputedOverall?: number;
}

export interface MovementSegment { employeeId: number; from: string; to?: string; hours: number }

export interface Movement {
  workItemId: number;
  fileNumber: string;
  currentAssigneeId?: number;
  receivedAt?: string;
  disposedAt?: string;
  segments:   MovementSegment[];
}
