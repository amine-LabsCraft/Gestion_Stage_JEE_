import { Mail, MapPin, Phone } from 'lucide-react';
import { SCHOOL } from '../../lib/school';

/** Sous la carte de connexion : coordonnées officielles de l’école. */
export function SchoolContact() {
  return (
    <section className="school-contact" aria-labelledby="contact-title">
      <h2 id="contact-title">Contacter l’école</h2>
      <address>
        <p>
          <MapPin size={18} aria-hidden />
          <span>
            {SCHOOL.address[0]}
            <br />
            {SCHOOL.address[1]}
          </span>
        </p>
        <p>
          <Phone size={18} aria-hidden />
          <span>
            {SCHOOL.phones.map(([label, href]) => (
              <a key={href} href={href}>
                {label}
              </a>
            ))}
            <span>Fax : {SCHOOL.fax}</span>
          </span>
        </p>
        <p>
          <Mail size={18} aria-hidden />
          <a href={`mailto:${SCHOOL.email}`}>{SCHOOL.email}</a>
        </p>
      </address>
    </section>
  );
}
