import { send } from './client';

/** A saved Find / Replace with pair, shared by every novel; `replace` is "" for "delete the matches". */
export interface SavedReplacement {
  id: number;
  find: string;
  replace: string;
  matchCase: boolean;
}

const BASE = '/api/saved-replacements';

/** Newest first. */
export async function listSavedReplacements(): Promise<SavedReplacement[]> {
  return (await send(BASE)).json();
}

/** A pair that is already saved is not saved twice. */
export async function saveReplacement(pair: Omit<SavedReplacement, 'id'>): Promise<SavedReplacement> {
  return (
    await send(BASE, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(pair),
    })
  ).json();
}

export async function deleteSavedReplacement(id: number): Promise<void> {
  await send(`${BASE}/${id}`, { method: 'DELETE' });
}
