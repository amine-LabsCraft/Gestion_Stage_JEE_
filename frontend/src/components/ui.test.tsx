import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Badge, ErrorSummary, Field, JumpLink, Pager } from './ui';

describe('composants', () => {
  it('le résumé d’erreurs reçoit le focus et lie chaque erreur à son champ', () => {
    const error = new ApiError(400, {
      code: 'VALIDATION_ERROR',
      detail: 'Certains champs sont invalides.',
      fieldErrors: [{ field: 'title', message: 'Obligatoire.' }],
    });
    render(
      <>
        <ErrorSummary error={error} form="offer" labels={{ title: 'Intitulé' }} />
        <Field form="offer" name="title" label="Intitulé" error={error}>
          {(p) => <input {...p} />}
        </Field>
      </>,
    );
    const alert = screen.getByRole('alert');
    expect(alert).toHaveFocus();
    expect(screen.getByRole('link', { name: 'Intitulé : Obligatoire.' })).toHaveAttribute('href', '#offer-title');
    const input = screen.getByLabelText('Intitulé');
    expect(input).toHaveAttribute('id', 'offer-title');
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveAccessibleDescription('Obligatoire.');
  });

  it('chaque état a un libellé textuel', () => {
    render(
      <>
        <Badge kind="APP" value="ACCEPTEE" />
        <Badge kind="DEF" value="PV_VALIDE" />
      </>,
    );
    expect(screen.getByText('Acceptée · à confirmer')).toHaveClass('wait');
    expect(screen.getByText('PV validé')).toBeInTheDocument();
  });
});

describe('repères d’une page longue', () => {
  function Where() {
    const { hash, state } = useLocation();
    return <output>{JSON.stringify({ hash, state })}</output>;
  }

  it('un accès direct place le focus sans changer l’adresse ni perdre la liste d’origine', () => {
    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/dossiers/1', state: { back: { to: '/liste?q=a', label: 'Liste' } } }]}
      >
        <JumpLink to="decision">Aller à la décision</JumpLink>
        <h2 id="decision" tabIndex={-1}>
          Décision
        </h2>
        <Where />
      </MemoryRouter>,
    );
    const before = screen.getByRole('status').textContent;
    fireEvent.click(screen.getByRole('link', { name: 'Aller à la décision' }));
    expect(screen.getByRole('heading', { name: 'Décision' })).toHaveFocus();
    expect(screen.getByRole('status')).toHaveTextContent(before!);
    expect(before).toContain('/liste?q=a');
    expect(window.location.hash).toBe('');
  });

  it('la pagination disparaît sur une page unique et ramène une page hors limites', () => {
    const go = vi.fn();
    const { rerender } = render(<Pager label="Pages" page={0} size={10} total={10} onChange={go} />);
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    rerender(<Pager label="Pages" page={0} size={10} total={11} onChange={go} />);
    expect(screen.getByRole('button', { name: 'Précédente' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Suivante' }));
    rerender(<Pager label="Pages" page={7} size={10} total={11} onChange={go} />);
    expect(screen.getByRole('button', { name: 'Suivante' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Précédente' }));
    expect(go.mock.calls).toEqual([[1], [1]]);
  });
});
