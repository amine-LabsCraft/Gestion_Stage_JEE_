import { useSearchParams } from 'react-router-dom';
import { useMe } from '../session/session';

export function useSelectedProgram() {
  const me = useMe();
  const [params] = useSearchParams();
  if (me.role !== 'COORDINATEUR') return undefined;
  return me.programs.find((program) => String(program.id) === params.get('programId'));
}

export function ProgramSelect() {
  const me = useMe();
  const [params, setParams] = useSearchParams();
  const program = useSelectedProgram();
  if (me.role !== 'COORDINATEUR' || me.programs.length < 2) return null;

  const change = (value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set('programId', value);
    else next.delete('programId');
    setParams(next);
  };
  return (
    <label className="field">Filière
      <select value={program?.id ?? ''} onChange={(event) => change(event.target.value)}>
        <option value="">Toutes mes filières</option>
        {me.programs.map((p) => <option key={p.id} value={p.id}>{p.code}</option>)}
      </select>
    </label>
  );
}
