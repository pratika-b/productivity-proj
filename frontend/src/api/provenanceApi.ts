import axiosInstance from './axiosInstance';
import type { Movement, ScoreRow, Trace, Verification } from '../types/productivity';

/** Provenance API: score -> contributing events, recomputation check, file movement. Returns the `data` of the envelope. */
export const provenanceApi = {
  scores: async (userId: number): Promise<ScoreRow[]> =>
    (await axiosInstance.get<{ data: ScoreRow[] }>('/productivity/scores', { params: { userId, limit: 24 } })).data.data,

  trace: async (scoreId: number): Promise<Trace> =>
    (await axiosInstance.get<{ data: Trace }>(`/productivity/scores/${scoreId}/trace`)).data.data,

  verify: async (scoreId: number): Promise<Verification> =>
    (await axiosInstance.get<{ data: Verification }>(`/productivity/scores/${scoreId}/verify`)).data.data,

  movement: async (workItemId: number): Promise<Movement> =>
    (await axiosInstance.get<{ data: Movement }>(`/eoffice/work-items/${workItemId}/movement`)).data.data,
};
