import { useState, type ReactNode } from 'react';
import { Eye, EyeOff } from 'lucide-react';
import { Link } from 'react-router-dom';

type Scene = 'campus' | 'atelier' | 'encadrement';

export function Access({ scene, children }: { scene: Scene; children: ReactNode }) {
  const login = scene === 'campus';
  const brand = <img className="brand" src="/stageensa-horizontal.svg" alt="StageENSA" width="182" height="44" />;
  return (
    <div className={login ? 'login' : 'login registration'}>
      <div className="login-content">
        {login ? brand : <Link className="brand-link" to="/connexion" aria-label="StageENSA, connexion">{brand}</Link>}
        <div className="login-access">{children}</div>
      </div>
      <picture className={`login-photo photo-${scene}`}>
        {scene === 'atelier' && (
          <source media="(min-width: 46.01rem)" srcSet="/photos/passage-atelier-portrait.webp" width={1024} height={1536} />
        )}
        <img src={`/photos/passage-${scene}.webp`}
          srcSet={login ? '/photos/passage-campus-640.webp 640w, /photos/passage-campus.webp 1024w' : undefined}
          sizes={login ? '(max-width: 46rem) 100vw, 54vw' : undefined}
          width={login ? 1024 : 1200} height={login ? 1536 : 800} alt="" fetchPriority="high" />
      </picture>
    </div>
  );
}

export function PasswordInput({ id, ...props }: React.ComponentProps<'input'> & { id: string }) {
  const [visible, setVisible] = useState(false);
  const label = visible ? 'Masquer le mot de passe' : 'Afficher le mot de passe';
  return (
    <div className="login-password">
      <input {...props} id={id} type={visible ? 'text' : 'password'} />
      <button type="button" aria-controls={id} aria-label={label} title={label}
        onClick={() => setVisible((value) => !value)}>
        {visible ? <EyeOff size={19} aria-hidden /> : <Eye size={19} aria-hidden />}
      </button>
    </div>
  );
}
