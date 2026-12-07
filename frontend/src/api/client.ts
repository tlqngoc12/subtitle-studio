import { afterTranslateStart } from '../lib/geminiQuota';

/** Typed client for the backend REST API (PLAN section 6). */

export type SourceType = 'MANUAL' | 'AUTO';

/** Where the current Vietsub came from: uploaded by hand, or translated by Gemini. */
export type ViSource = 'MANUAL' | 'AUTO';

export type TranslationStatus = 'TRANSLATING' | 'FAILED';

/** Why Lấy Engsub with a profile did not start a translation. */
export type SkipReason =
  | 'GEMINI_NOT_CONFIGURED'
  | 'VIDEO_TOO_LONG'
  | 'VIETSUB_MANUAL'
  | 'VIETSUB_EXISTS'
  | 'TRANSLATION_IN_PROGRESS';

export interface PromptProfiles {
  configured: boolean;
  profiles: string[];
}

export type EditStatus = 'IN_PROGRESS' | 'DONE';

export interface VideoDto {
  id: string;
  title: string;
  channel: string | null;
  durationSec: number | null;
  subLang: string;
  subSource: SourceType;
  cueCount: number;
  fetchedAt: string;
  thumbnailUrl: string;
  viCueCount: number;
  viUpdatedAt: string | null;
  viSource: ViSource | null;
  translationStatus: TranslationStatus | null;
  translationError: string | null;
  translationProfile: string | null;
  /** Gemini model translating now (while TRANSLATING) or that translated the AUTO Vietsub; null = unknown. */
  translationModel: string | null;
  /** True when a fallback model (not the main one) translated the AUTO Vietsub, so it may be worth translating again. */
  translatedByFallback: boolean;
  /** How far the hand-editing of the Vietsub has got; null = not edited yet. Only DONE videos are published. */
  editStatus: EditStatus | null;
  /** True when `<id>.vi_manual.srt` exists on disk, so the editor can reload the Vietsub from it. */
  viManualFile: boolean;
  /** "2/3" while part 2 of 3 of a long video is being translated; null/absent otherwise. */
  activePart?: string | null;
}

/** One Vietsub line, timed by the uploaded .srt file. */
export interface ViCue {
  startMs: number;
  endMs: number;
  text: string;
}

export interface CueDto {
  idx: number;
  startMs: number;
  endMs: number;
  text: string;
}

/** One rejected input of an INVALID_BLOCK problem, e.g. `items[2].value`. */
export interface FieldError {
  field: string;
  message: string;
}

/** A failed API call. `code` comes from the ProblemDetail body; status 0 + NETWORK means no response. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | null,
    readonly detail: string,
    readonly fieldErrors: FieldError[] = [],
    /** Extra ProblemDetail properties some codes carry (NOVEL_TRANSLATION_BUSY: `reason`, `chapterTitle`; INVALID_SETTING: `field`). */
    readonly extra: { reason?: string; chapterTitle?: string; field?: string } = {},
  ) {
    super(detail);
    this.name = 'ApiError';
  }
}

export async function send(path: string, init?: RequestInit): Promise<Response> {
  let res: Response;
  try {
    res = await fetch(path, init);
  } catch (e) {
    throw new ApiError(0, 'NETWORK', e instanceof Error ? e.message : String(e));
  }
  if (!res.ok) {
    let code: string | null = null;
    let detail = res.statusText || `HTTP ${res.status}`;
    let fieldErrors: FieldError[] = [];
    const extra: { reason?: string; chapterTitle?: string; field?: string } = {};
    try {
      const problem = await res.json();
      code = typeof problem.code === 'string' ? problem.code : null;
      detail = typeof problem.detail === 'string' ? problem.detail : detail;
      if (Array.isArray(problem.errors)) fieldErrors = problem.errors;
      if (typeof problem.reason === 'string') extra.reason = problem.reason;
      if (typeof problem.chapterTitle === 'string') extra.chapterTitle = problem.chapterTitle;
      if (typeof problem.field === 'string') extra.field = problem.field;
    } catch {
      // body was not JSON; keep the status text
    }
    throw new ApiError(res.status, code, detail, fieldErrors, extra);
  }
  return res;
}

/** Fetches the English subtitles; with a `profile`, the backend also starts a Gemini translation when allowed. */
export async function fetchVideo(
  url: string,
  profile?: string,
): Promise<{ video: VideoDto; created: boolean; skipReason: SkipReason | null }> {
  const request = send('/api/videos', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(profile ? { url, profile } : { url }),
  });
  // with a profile the backend may also start a Gemini translation, so check the quota afterwards
  const res = await (profile ? afterTranslateStart(request) : request);
  const { skipReason, ...video } = await res.json();
  return { video: video as VideoDto, created: res.status === 201, skipReason: skipReason ?? null };
}

export async function getPromptProfiles(): Promise<PromptProfiles> {
  return (await send('/api/prompt-profiles')).json();
}

/** "Dịch lại bằng Gemini": returns the video, now TRANSLATING. */
export async function translateVideo(id: string, profile: string): Promise<VideoDto> {
  return (
    await afterTranslateStart(
      send(`/api/videos/${encodeURIComponent(id)}/translate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ profile }),
      }),
    )
  ).json();
}

export async function listVideos(): Promise<VideoDto[]> {
  return (await send('/api/videos')).json();
}

export async function getCues(id: string): Promise<CueDto[]> {
  return (await send(`/api/videos/${encodeURIComponent(id)}/cues`)).json();
}

/** Replaces the English cues with an uploaded .srt/.vtt; the AUTO Vietsub and any partial translation are deleted. */
export async function replaceEnglish(id: string, file: File): Promise<VideoDto> {
  const form = new FormData();
  form.append('file', file);
  return (await send(`/api/videos/${encodeURIComponent(id)}/english`, { method: 'POST', body: form })).json();
}

export async function deleteVideo(id: string): Promise<void> {
  await send(`/api/videos/${encodeURIComponent(id)}`, { method: 'DELETE' });
}

export function srtUrl(id: string): string {
  return `/api/videos/${encodeURIComponent(id)}/subtitle.srt`;
}

export async function getVideo(id: string): Promise<VideoDto> {
  return (await send(`/api/videos/${encodeURIComponent(id)}`)).json();
}

/** Replaces the Vietsub of a video that already has one (the endpoint takes a bare video id as `url`). */
export async function replaceVietsub(id: string, file: File): Promise<VideoDto> {
  const form = new FormData();
  form.append('url', id);
  form.append('file', file);
  return (await send('/api/vietsub', { method: 'POST', body: form })).json();
}

export async function getVietsub(id: string): Promise<ViCue[]> {
  return (await send(`/api/videos/${encodeURIComponent(id)}/vietsub`)).json();
}

export async function deleteVietsub(id: string): Promise<void> {
  await send(`/api/videos/${encodeURIComponent(id)}/vietsub`, { method: 'DELETE' });
}

/** Download URL of the stored Vietsub as `{title}_{id}.vi.srt`. */
export function viSrtUrl(id: string): string {
  return `/api/videos/${encodeURIComponent(id)}/subtitle.vi.srt`;
}

/**
 * Saves the edited text of every Vietsub line (timing stays). `baseUpdatedAt` is the `viUpdatedAt` the lines were
 * loaded with; a 409 means the Vietsub changed meanwhile. The video comes back as MANUAL.
 */
export async function saveVietsubText(id: string, baseUpdatedAt: string | null, texts: readonly string[]): Promise<VideoDto> {
  return (
    await send(`/api/videos/${encodeURIComponent(id)}/vietsub/text`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ baseUpdatedAt, lines: texts.map((text, idx) => ({ idx, text })) }),
    })
  ).json();
}

/** Replaces every line with the content of `<id>.vi_manual.srt` on disk; the edit status is kept. */
export async function reloadVietsubFromFile(id: string): Promise<VideoDto> {
  return (await send(`/api/videos/${encodeURIComponent(id)}/vietsub/reload-file`, { method: 'POST' })).json();
}

/** Marks the Vietsub as done or back in progress (MANUAL Vietsub only). Does not change the text. */
export async function setEditStatus(id: string, status: EditStatus): Promise<VideoDto> {
  return (
    await send(`/api/videos/${encodeURIComponent(id)}/edit-status`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status }),
    })
  ).json();
}
