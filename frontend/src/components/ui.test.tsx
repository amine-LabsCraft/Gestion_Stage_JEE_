import { render, screen } from '@testing-library/react';
import { ApiError } from '../api/client';
import { Badge, ErrorSummary, Field } from './ui';

describe('composants', () => {
  it('le résumé d’erreurs reçoit le focus et lie chaque erreur à son champ', () => {
    const error = new ApiError(400, { code: 'VALIDATION_ERROR', detail: 'Certains champs sont invalides.', fieldErrors: [{ field: 'title', message: 'Obligatoire.' }] });
    render(<>
      <ErrorSummary error={error} form="offer" labels={{ title: 'Intitulé' }} />
      <Field form="offer" name="title" label="Intitulé" error={error}>{(p) => <input {...p} />}</Field>
    </>);
    const alert = screen.getByRole('alert');
    expect(alert).toHaveFocus();
    expect(screen.getByRole('link', { name: 'Intitulé : Obligatoire.' })).toHaveAttribute('href', '#offer-title');
    const input = screen.getByLabelText('Intitulé');
    expect(input).toHaveAttribute('id', 'offer-title');
    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(input).toHaveAccessibleDescription('Obligatoire.');
  });

  it('chaque état a un libellé textuel', () => {
    render(<><Badge kind="APP" value="ACCEPTEE" /><Badge kind="DEF" value="PV_VALIDE" /></>);
    expect(screen.getByText('Acceptée · à confirmer')).toHaveClass('wait');
    expect(screen.getByText('PV validé')).toBeInTheDocument();
  });
});
