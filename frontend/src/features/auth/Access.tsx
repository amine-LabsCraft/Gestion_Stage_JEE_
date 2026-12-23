import { useState, type ReactNode } from 'react';
import { Eye, EyeOff } from 'lucide-react';

type AccessProps = { wide?: boolean; after?: ReactNode; children: ReactNode };

export function Access({ wide = false, after, children }: AccessProps) {
  return (
    <div className={wide ? 'login registration' : 'login'}>
      <header className="school-heading">
        <div className="school-identity">
          <img src="/universite.jpeg" width="490" height="567" alt="" />
          <p>
            Université Sultan Moulay Slimane
            <strong>ENSA Khouribga</strong>
          </p>
          <img src="/ensa.jpeg" width="426" height="267" alt="" />
        </div>
      </header>
      <div className="login-content">
        <div className="login-access">{children}</div>
        {after}
      </div>
      <footer className="login-footer">
        <img src="/stageensa-horizontal.svg" alt="StageENSA" width="182" height="44" />
      </footer>
    </div>
  );
}

export function PasswordInput({ id, ...props }: React.ComponentProps<'input'> & { id: string }) {
  const [visible, setVisible] = useState(false);
  const label = visible ? 'Masquer le mot de passe' : 'Afficher le mot de passe';
  return (
    <div className="login-password">
      <input {...props} id={id} type={visible ? 'text' : 'password'} />
      <button
        type="button"
        aria-controls={id}
        aria-label={label}
        title={label}
        onClick={() => setVisible((value) => !value)}
      >
        {visible ? <EyeOff size={19} aria-hidden /> : <Eye size={19} aria-hidden />}
      </button>
    </div>
  );
}
