const tabs = Array.from(document.querySelectorAll('[role=tab]'));
const panelId = tab => tab.getAttribute('aria-controls');

function showPanel(id, { focus = false, push = false } = {}) {
  for (const tab of tabs) {
    const active = panelId(tab) === id;
    tab.setAttribute('aria-selected', String(active));
    tab.tabIndex = active ? 0 : -1;
    document.getElementById(panelId(tab)).hidden = !active;
    if (active && focus) tab.focus();
  }

  if (push && location.hash !== `#${id}`) history.pushState(null, '', `#${id}`);
}

for (const tab of tabs) {
  tab.addEventListener('click', () => showPanel(panelId(tab), { push: true }));
  tab.addEventListener('keydown', event => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      showPanel(panelId(tab), { push: true });
      return;
    }
    const index = tabs.indexOf(tab);
    const next = {
      ArrowLeft: (index + tabs.length - 1) % tabs.length,
      ArrowRight: (index + 1) % tabs.length,
      Home: 0,
      End: tabs.length - 1,
    }[event.key];
    if (next === undefined) return;
    event.preventDefault();
    tabs[next].focus();
  });
}

for (const button of document.querySelectorAll('[data-goto]')) {
  button.addEventListener('click', () => {
    showPanel(button.dataset.goto, { focus: true, push: true });
    window.scrollTo(0, 0);
  });
}

function showRoute() {
  const id = location.hash.slice(1);
  if (id === 'contenu') return;
  const tab = tabs.find(candidate => panelId(candidate) === id);
  showPanel(panelId(tab ?? tabs[0]), { focus: tabs.includes(document.activeElement) });
}

window.addEventListener('popstate', showRoute);
window.addEventListener('hashchange', showRoute);
showRoute();

const filters = document.querySelector('#offer-filters');
const offers = Array.from(document.querySelectorAll('.offer'));
const count = document.querySelector('#offer-count');
const empty = document.querySelector('#offer-empty');
const pagination = document.querySelector('#offer-pagination');
const pageLabel = document.querySelector('#offer-page');
const previous = document.querySelector('#offer-prev');
const next = document.querySelector('#offer-next');
const pageSize = 2;
const fields = ['type', 'city', 'company', 'skill'];
let matches = offers;
let page = 0;

function normalise(text) {
  return text.toLocaleLowerCase('fr').normalize('NFD').replace(/\p{Diacritic}/gu, '').trim();
}

function showOffers() {
  const visible = new Set(matches.slice(page * pageSize, (page + 1) * pageSize));
  const pages = Math.ceil(matches.length / pageSize);
  for (const offer of offers) offer.hidden = !visible.has(offer);
  const label = `${matches.length} ${matches.length === 1 ? 'offre' : 'offres'}`;
  count.textContent = pages > 1 ? `${label} · page ${page + 1} sur ${pages}` : label;
  empty.hidden = matches.length > 0;
  pagination.hidden = pages < 2;
  pageLabel.textContent = `Page ${page + 1} sur ${pages}`;
  previous.disabled = page === 0;
  next.disabled = page + 1 >= pages;
}

filters.addEventListener('submit', event => {
  event.preventDefault();
  const values = new FormData(filters);
  const query = normalise(values.get('query'));
  matches = offers.filter(offer => normalise(offer.textContent).includes(query)
    && fields.every(field => !values.get(field) || offer.dataset[field] === values.get(field)));
  page = 0;
  showOffers();
});

filters.addEventListener('reset', () => {
  matches = offers;
  page = 0;
  showOffers();
});

previous.addEventListener('click', () => {
  page -= 1;
  showOffers();
  if (previous.disabled) next.focus();
});

next.addEventListener('click', () => {
  page += 1;
  showOffers();
  if (next.disabled) previous.focus();
});

showOffers();
