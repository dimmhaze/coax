const catalog = window.coaxCatalog || {
  songs: [
    { title: 'Yellow', artist: 'Coldplay', image: 'album-parachutes.png' },
    { title: 'My Only Vice', artist: 'Justice, The Weeknd', image: 'track-01.jpg' },
    { title: 'Angel Of My Dreams', artist: 'JADE, Lara Raj', image: 'track-01.jpg' },
    { title: 'On Me', artist: 'USHER', image: 'track-03.jpg' },
    { title: 'Never Said Goodbye', artist: 'Kameron Marlowe', image: 'track-08.jpg' },
    { title: 'Gracias Pero No', artist: 'Carín León', image: 'track-10.jpg' },
    { title: 'Everyday', artist: 'FattMack', image: 'track-05.jpg' },
    { title: "The Great Divide", artist: 'Noah Kahan', image: 'album-11.jpg' },
    { title: 'NITROUS', artist: 'Don Toliver', image: 'album-05.jpg' },
    { title: 'Faded', artist: 'HUGEL, A Boogie wit da Hoodie', image: 'track-02.jpg' }
  ],
  albums: [
    { title: 'Dune: Part Three', artist: 'Hans Zimmer', image: 'album-01.jpg' },
    { title: 'Supercycle (Live)', artist: 'twenty one pilots', image: 'album-02.jpg' },
    { title: 'While The Flood Rages', artist: 'Max Richter', image: 'album-03.jpg' },
    { title: 'VISIONS IN THE NIGHT', artist: 'Kid Cudi, RAGER', image: 'album-04.jpg' },
    { title: 'NITROUS', artist: 'Don Toliver', image: 'album-05.jpg' },
    { title: 'The Debut', artist: 'Emile Mosseri', image: 'album-06.jpg' },
    { title: 'On Tha Run 2', artist: 'Baby Osamaa', image: 'album-07.jpg' },
    { title: 'Grand Theft Auto VI: Original Score', artist: 'Justice', image: 'album-08.jpg' },
    { title: '50 Years From Home', artist: 'Vince Gill', image: 'album-09.jpg' },
    { title: 'Live From The Great Divide', artist: 'Noah Kahan', image: 'album-10.jpg' },
    { title: 'THIS SYMPHONY MAY CONTAIN HOPE.', artist: 'RAYE', image: 'album-11.jpg' },
    { title: 'Sessions', artist: 'Balu Brigada', image: 'album-12.jpg' }
  ]
};

const songs = catalog.songs;
const albums = catalog.albums;
const titleEl = document.querySelector('[data-view-title]');
const views = [...document.querySelectorAll('[data-app-view]')];
const navButtons = [...document.querySelectorAll('[data-view-link]')];
const toastBox = document.querySelector('[data-toast-box]');
let toastTimer;
let currentSong = { title: 'Yellow', artist: 'Coldplay', image: 'album-parachutes.png' };
let playing = false;

function notify(message) {
  if (!toastBox) return;
  toastBox.textContent = message;
  toastBox.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toastBox.classList.remove('show'), 2600);
}

function setView(name) {
  const valid = views.some((view) => view.dataset.appView === name) ? name : 'home';
  views.forEach((view) => { view.hidden = view.dataset.appView !== valid; });
  navButtons.forEach((button) => button.classList.toggle('active', button.dataset.viewLink === valid));
  const titles = { home: 'Listen', search: 'Find music', new: 'Discover', library: 'Saved music', together: 'Listen Together', settings: 'Preferences' };
  if (titleEl) titleEl.textContent = titles[valid];
  const url = new URL(window.location.href);
  if (valid === 'home') url.searchParams.delete('view'); else url.searchParams.set('view', valid);
  history.replaceState({}, '', `${url.pathname}${url.search}${url.hash}`);
}

function play(song) {
  currentSong = song;
  document.querySelector('[data-now-title]').textContent = song.title;
  document.querySelector('[data-now-artist]').textContent = song.artist;
  const cover = document.querySelector('.now-playing img');
  if (cover) cover.src = `assets/${song.image}`;
  playing = true;
  updatePlayButton();
  notify(`${song.title} is selected in this interface preview; no audio is streamed.`);
}

function updatePlayButton() {
  const button = document.querySelector('[data-player-toggle]');
  if (!button) return;
  button.textContent = playing ? 'Ⅱ' : '▶';
  button.setAttribute('aria-label', playing ? 'Pause' : 'Play');
  const seek = document.querySelector('[data-seek]');
  if (seek) seek.style.width = playing ? '39%' : '28%';
}

function trackRow(song, index) {
  return `<div class="app-track-row" role="button" tabindex="0" data-play-index="${index}"><span class="app-track-number">${String(index + 1).padStart(2, '0')}</span><img src="assets/${song.image}" alt=""><span class="app-track-meta"><strong>${escapeHtml(song.title)}</strong><span>${escapeHtml(song.artist)}</span></span><span class="app-track-album">Sample</span><button type="button" aria-label="Select ${escapeHtml(song.title)} in preview" data-play-index="${index}">▶</button></div>`;
}

function shelfCard(album, index) {
  return `<article class="app-shelf-card" tabindex="0" role="button" data-play-album="${index}"><img src="assets/${album.image}" alt=""><strong>${escapeHtml(album.title)}</strong><span>${escapeHtml(album.artist)}</span></article>`;
}

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[char]));
}

document.querySelector('[data-app-shelves]')?.replaceChildren();
const homeShelves = document.querySelector('[data-app-shelves]');
if (homeShelves) homeShelves.innerHTML = albums.slice(2, 7).map((album, index) => shelfCard(album, index + 2)).join('');
const newShelves = document.querySelector('[data-new-shelves]');
if (newShelves) newShelves.innerHTML = albums.map((album, index) => shelfCard(album, index)).join('');
const homeList = document.querySelector('[data-app-track-list]');
if (homeList) homeList.innerHTML = songs.slice(0, 6).map(trackRow).join('');

function search(query) {
  const value = query.trim().toLowerCase();
  const results = [...songs, ...albums].filter((item) => !value || `${item.title} ${item.artist}`.toLowerCase().includes(value));
  const container = document.querySelector('[data-search-results]');
  if (!container) return;
  container.innerHTML = results.length ? results.slice(0, 14).map((item, index) => trackRow(item, index % songs.length)).join('') : '<div class="app-empty">No matches yet. Try a different search.</div>';
}

document.querySelector('[data-search-input]')?.addEventListener('input', (event) => {
  setView('search');
  search(event.target.value);
});
document.querySelector('[data-search-input]')?.addEventListener('focus', () => {
  if (document.querySelector('[data-search-input]').value) setView('search');
});
document.addEventListener('click', (event) => {
  const viewLink = event.target.closest('[data-view-link]');
  if (viewLink) {
    event.preventDefault();
    setView(viewLink.dataset.viewLink);
    if (viewLink.dataset.viewLink === 'search') document.querySelector('[data-search-input]')?.focus();
  }
  const playIndex = event.target.closest('[data-play-index]');
  if (playIndex) {
    event.preventDefault();
    play(songs[Number(playIndex.dataset.playIndex) % songs.length]);
  }
  const albumItem = event.target.closest('[data-play-album]');
  if (albumItem) {
    const album = albums[Number(albumItem.dataset.playAlbum)];
    play({ ...album });
  }
  const featured = event.target.closest('[data-play-track]');
  if (featured) play({ title: featured.dataset.playTrack, artist: 'Coldplay', image: 'album-parachutes.png' });
  const toastButton = event.target.closest('[data-toast]');
  if (toastButton) notify(toastButton.dataset.toast);
});

document.addEventListener('keydown', (event) => {
  const item = event.target.closest('[data-play-index], [data-play-album]');
  if (item && (event.key === 'Enter' || event.key === ' ')) {
    event.preventDefault();
    item.click();
  }
});

document.querySelector('[data-player-toggle]')?.addEventListener('click', () => {
  playing = !playing;
  updatePlayButton();
  notify(playing ? 'Preview controls changed; no audio is streamed.' : 'The interface preview is paused.');
});

document.querySelector('[data-like]')?.addEventListener('click', (event) => {
  const button = event.currentTarget;
  const liked = button.getAttribute('aria-pressed') === 'true';
  button.setAttribute('aria-pressed', String(!liked));
  button.textContent = liked ? '♡' : '♥';
  notify(liked ? 'Removed from the preview.' : 'Marked in the preview.');
});

const initial = new URLSearchParams(window.location.search).get('view') || 'home';
setView(initial);
