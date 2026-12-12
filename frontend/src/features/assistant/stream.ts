import { api } from '../../api/client';

export interface Passage {
  source?: string;
  text: string;
}

export async function ask(question: string, reset: boolean, signal: AbortSignal,
                          onPassage: (passage: Passage) => void): Promise<string[]> {
  const csrf = await api.refreshCsrf();
  const response = await fetch('/api/chat/stream', {
    method: 'POST',
    signal,
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf },
    body: JSON.stringify({ question, reset }),
  });
  if (!response.ok || !response.body) {
    const detail = await response.json().catch(() => null);
    throw new Error(detail?.detail || 'Impossible de joindre l’assistant.');
  }
  const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
  let buffer = '';
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += value;
      const frames = buffer.split(/\r?\n\r?\n/);
      buffer = frames.pop() ?? '';
      for (const frame of frames) {
        const lines = frame.split(/\r?\n/);
        const type = lines.find((line) => line.startsWith('event:'))?.slice(6).trim();
        const data = lines.filter((line) => line.startsWith('data:')).map((line) => line.slice(5)).join('\n');
        if (!data) continue;
        const event = JSON.parse(data);
        if (type === 'passage') onPassage(event);
        if (type === 'error') throw new Error(event.detail);
        if (type === 'done') return event.suggestions;
      }
    }
    throw new Error('La réponse a été interrompue.');
  } finally {
    await reader.cancel();
  }
}
