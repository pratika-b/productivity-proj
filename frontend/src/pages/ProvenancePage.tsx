import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useQuery, useMutation } from '@tanstack/react-query';
import { ShieldCheck, ShieldAlert, GitCommitVertical, Search } from 'lucide-react';
import Card from '../components/ui/Card';
import { authApi } from '../api/authApi';
import { provenanceApi } from '../api/provenanceApi';
import type { ComponentKey, TraceSource, Verification } from '../types/productivity';

const LABELS: Record<ComponentKey, string> = {
  GOAL_ACHIEVEMENT: 'Goal achievement',
  TIMELINESS: 'Timeliness',
  QUALITY: 'Quality',
  WORKLOAD: 'Workload',
};

const fmt = (n?: number | null) => (n === undefined || n === null ? '—' : n.toFixed(2));
const day = (s?: string) => (s ? s.slice(0, 10) : '—');
const short = (h?: string) => (h ? `${h.slice(0, 12)}…` : '—');

/**
 * Score provenance: pick a score, see its components and, for each, the exact events/tasks/goals behind it, then ask
 * the server to recompute the score from the event log and report whether anything was tampered with.
 */
export default function ProvenancePage() {
  const [params, setParams] = useSearchParams();
  // The app shell has no AuthProvider yet (Phase-1 scaffold), so the default employee comes from /auth/me directly.
  const me = useQuery({ queryKey: ['me'], queryFn: authApi.me, retry: 0, enabled: !params.get('userId') });
  const userId = Number(params.get('userId') ?? me.data?.id ?? 0);
  const [userInput, setUserInput] = useState(String(userId || ''));
  const [scoreId, setScoreId] = useState<number | null>(null);
  const [openFile, setOpenFile] = useState<number | null>(null);

  const scores = useQuery({ queryKey: ['prov-scores', userId], queryFn: () => provenanceApi.scores(userId), enabled: userId > 0 });
  const selected = scoreId ?? scores.data?.[0]?.id ?? null;
  const trace = useQuery({ queryKey: ['prov-trace', selected], queryFn: () => provenanceApi.trace(selected!), enabled: selected !== null });
  const verify = useMutation({ mutationFn: (id: number) => provenanceApi.verify(id) });
  const movement = useQuery({ queryKey: ['prov-move', openFile], queryFn: () => provenanceApi.movement(openFile!), enabled: openFile !== null, retry: 0 });

  const score = trace.data?.score;
  const v: Verification | undefined = verify.data && verify.data.scoreId === selected ? verify.data : undefined;

  return (
    <div className="space-y-6 animate-fade-in">
      <div className="page-header">
        <div>
          <h1 className="flex items-center gap-2"><GitCommitVertical className="h-6 w-6 text-primary-600" />Score provenance</h1>
          <p className="mt-1 text-sm text-surface-400">
            Every score is a function of the e-Office event log, the linking-rule version and the weight version. Pick a score to see which
            events produced it, then recompute it on the server to check nothing was altered.
          </p>
        </div>
        <form className="flex items-center gap-2" onSubmit={(e) => { e.preventDefault(); setParams({ userId: userInput }); setScoreId(null); }}>
          <label className="text-xs text-surface-500" htmlFor="uid">Employee id</label>
          <input id="uid" className="w-24 rounded border border-surface-200 px-2 py-1 text-sm" value={userInput} onChange={(e) => setUserInput(e.target.value)} />
          <button className="rounded bg-primary-600 px-3 py-1 text-sm text-white" type="submit"><Search className="inline h-3 w-3" /> Load</button>
        </form>
      </div>

      {userId <= 0 && <p className="text-sm text-surface-400">Enter an employee id to load their scores.</p>}
      {scores.isError && <p className="text-sm text-danger-dark">Could not load scores (are you allowed to view this employee?).</p>}

      {scores.data && (
        <Card padding="none">
          <Card.Body>
            <table className="w-full text-sm" aria-label="scores">
              <thead><tr className="text-left text-surface-400"><th className="py-1">Period</th><th>Overall</th><th>Computed</th><th>Rule set</th><th>Inputs hash</th></tr></thead>
              <tbody>
                {scores.data.map((s) => (
                  <tr key={s.id} onClick={() => setScoreId(s.id)}
                      className={`cursor-pointer border-t border-surface-100 ${s.id === selected ? 'bg-primary-50' : ''}`}>
                    <td className="py-1">{day(s.periodStart)} → {day(s.periodEnd)}</td>
                    <td className="font-medium">{fmt(s.overall)}</td>
                    <td>{day(s.computedAt)}</td>
                    <td>{s.ruleSetVersion ?? '—'}</td>
                    <td className="font-mono text-xs">{short(s.inputsHash)}</td>
                  </tr>
                ))}
                {scores.data.length === 0 && <tr><td colSpan={5} className="py-4 text-surface-400">No scores computed for this employee yet.</td></tr>}
              </tbody>
            </table>
          </Card.Body>
        </Card>
      )}

      {score && trace.data && (
        <>
          <Card>
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div>
                <div className="text-3xl font-semibold">{fmt(score.overall)}</div>
                <div className="text-xs text-surface-400">{trace.data.formula}</div>
                <div className="mt-1 text-xs text-surface-500">
                  weight set {score.weightSetId} · rule set {score.ruleSetVersion ?? '—'} · events ingested up to {score.ingestCutoff ?? '—'}
                </div>
                <div className="text-xs font-mono text-surface-500">result {short(score.resultHash)} · inputs {short(score.inputsHash)}</div>
              </div>
              <div className="text-right">
                <button className="rounded bg-surface-800 px-3 py-2 text-sm text-white" disabled={verify.isPending} onClick={() => verify.mutate(score.id)}>
                  {verify.isPending ? 'Recomputing…' : 'Recompute & verify'}
                </button>
                {v && (
                  <div role="status" className={`mt-2 flex items-center justify-end gap-1 text-sm ${v.tamperDetected ? 'text-danger-dark' : 'text-success-dark'}`}>
                    {v.tamperDetected ? <ShieldAlert className="h-4 w-4" /> : <ShieldCheck className="h-4 w-4" />}
                    <strong>{v.verdict}</strong>
                    {v.verdict === 'VERIFIED_STALE' && <span> — {v.staleEvents} event(s) arrived after this score; recompute to include them</span>}
                  </div>
                )}
                {v && v.findings.length > 0 && (
                  <ul className="mt-1 text-left text-xs text-danger-dark">{v.findings.map((f) => <li key={f.code + f.detail}><b>{f.code}</b>: {f.detail}</li>)}</ul>
                )}
                {v && <div className="mt-1 text-xs text-surface-500">stored {fmt(v.storedOverall)} · recomputed {fmt(v.recomputedOverall)}</div>}
                {verify.isError && <div className="mt-2 text-xs text-danger-dark">Verification request failed.</div>}
              </div>
            </div>
          </Card>

          <div className="grid gap-4 md:grid-cols-2">
            {(Object.keys(LABELS) as ComponentKey[]).map((k) => {
              const c = trace.data.components[k];
              return (
                <Card key={k}>
                  <div className="flex items-baseline justify-between">
                    <h3 className="font-medium">{LABELS[k]}</h3>
                    <span className="text-sm">{fmt(c.value)} <span className="text-xs text-surface-400">× weight {c.appliedWeight.toFixed(3)}</span></span>
                  </div>
                  <div className="mb-2 text-xs text-surface-400">{c.sourceCount} contributing record(s)</div>
                  <ul className="max-h-56 space-y-1 overflow-auto text-xs">
                    {c.sources.map((s: TraceSource) => (
                      <li key={`${s.type}-${s.id}-${s.note}`} className="rounded bg-surface-50 px-2 py-1">
                        <span className="badge-neutral mr-1">{s.type}</span>#{s.id}
                        {s.record?.fileNumber && <> · file <b>{String(s.record.fileNumber)}</b></>}
                        {s.record?.type && <> · {String(s.record.type)}</>}
                        {s.record?.occurredAt && <> · {String(s.record.occurredAt).slice(0, 16).replace('T', ' ')}</>}
                        {s.note && <div className="text-surface-500">{s.note}</div>}
                        {s.record?.workItemId && (
                          <button className="text-primary-600 underline" onClick={() => setOpenFile(Number(s.record!.workItemId))}>show who held the file</button>
                        )}
                      </li>
                    ))}
                    {c.sources.length === 0 && <li className="text-surface-400">No records in this period.</li>}
                  </ul>
                </Card>
              );
            })}
          </div>
        </>
      )}

      {openFile !== null && (
        <Card>
          <div className="flex justify-between"><h3 className="font-medium">File movement (rebuilt from events)</h3>
            <button className="text-xs underline" onClick={() => setOpenFile(null)}>close</button></div>
          {movement.isError && <p className="text-xs text-danger-dark">Not available for your role.</p>}
          {movement.data && (
            <table className="mt-2 w-full text-xs">
              <thead><tr className="text-left text-surface-400"><th>Holder (employee id)</th><th>From</th><th>To</th><th>Hours</th></tr></thead>
              <tbody>{movement.data.segments.map((sg, i) => (
                <tr key={i} className="border-t border-surface-100"><td>{sg.employeeId}</td><td>{sg.from.slice(0, 16).replace('T', ' ')}</td>
                  <td>{sg.to ? sg.to.slice(0, 16).replace('T', ' ') : 'still holding'}</td><td>{sg.hours.toFixed(1)}</td></tr>))}
              </tbody>
            </table>
          )}
          {movement.data && <p className="mt-1 text-xs text-surface-400">Work-item row shows current assignee {movement.data.currentAssigneeId ?? '—'}; replay credits each holder above.</p>}
        </Card>
      )}
    </div>
  );
}
