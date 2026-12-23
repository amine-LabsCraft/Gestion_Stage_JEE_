import { useState } from 'react';

function initials(name: string | null) {
  // Un titre abrégé (« Pr. », « Dr. ») ne compte pas dans les initiales.
  const parts = (name ?? '').split(/\s+/).filter((part) => part && !part.endsWith('.'));
  return [parts[0], parts.length > 1 ? parts[parts.length - 1] : ''].map((part) => part?.[0] ?? '').join('');
}

/** Photo du compte connecté, ou ses initiales. Le nom figure toujours à côté : l’image reste décorative. */
export function Avatar({ name, version, large }: { name: string | null; version?: number | null; large?: boolean }) {
  const [failed, setFailed] = useState<number | null>(null);
  const className = large ? 'initials large' : 'initials';
  if (version && failed !== version)
    return (
      <img
        className={className}
        src={`/api/v1/me/photo?v=${version}`}
        width="320"
        height="320"
        alt=""
        onError={() => setFailed(version)}
      />
    );
  return (
    <span className={className} aria-hidden>
      {initials(name)}
    </span>
  );
}
