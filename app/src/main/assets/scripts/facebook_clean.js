// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

// Facebook mobile web (m.facebook.com/reel). Class-nya acak dan tidak ada <a>, jadi pengenalan
// memakai susunan lapisan: daftar video adalah kontainer gulir ber-snap, sisanya elemen situs.

// === KALIBRASI ==============================================================================
// Hasil inspeksi chrome://inspect ditaruh di sini. Contoh: '[aria-label="X"]', '[data-nama="y"]'
// Utamakan aria-label dan role; class seperti "wbloks_106" berubah setiap kali halaman dimuat.
const CALIBRATION = {
  hide: [], // disembunyikan
  inert: [], // tetap terlihat, tetapi tidak bisa diketuk
};
/** Label avatar komentator, mis. "Profil, NAMA". */
const AVATAR_LABEL = /^[^,、]{2,24}[,、]\s*\S/;
/** Awal label tombol audio/musik di atas video. */
const AUDIO_LABEL = /^(original (audio|sound)|(audio|suara) asli|(use|see|view|open)( this)? audio|(gunakan|pakai|lihat|buka) audio|(audio|music|musik|lagu|song)\s*[:·]|オリジナル(音源|楽曲)|原音|원본 (오디오|사운드))/i;
/** Tulisan tombol suara di kiri atas selama video masih senyap. */
const UNMUTE_TEXT = /(batalkan|membatalkan) senyap|aktifkan suara|unmute|turn on sound|ミュート(を)?解除|音声をオン|음소거 ?(를 )?해제/i;
// ============================================================================================

// Setelah ditinggal beberapa menit, Facebook menyambut tab yang terlihat lagi dengan membuang feed dan membuka beranda.
stayVisible();

const BAR_MAX_HEIGHT = 120;
const EDGE = 24; // Navigasi bawah melayang beberapa piksel dari tepi layar.

const snapsVertically = el => getComputedStyle(el).scrollSnapType.startsWith('y');
let knownFeed = null;
function findFeed() {
  // Videonya bisa hilang sesaat selagi Facebook menggantinya, padahal feed-nya masih tampil.
  if (knownFeed?.isConnected && isVisible(knownFeed)) return knownFeed;
  for (let el = document.querySelector('video'); el && el !== document.body; el = el.parentElement) {
    if (snapsVertically(el)) return (knownFeed = el);
  }
  return null;
}

/** Lapisan melayang sering dibungkus elemen setinggi 0; ambil isi pertamanya yang punya ukuran. */
function visibleLayer(el) {
  while (el && el.getBoundingClientRect().height === 0) el = el.firstElementChild;
  return el;
}

/** Header dan navigasi bawah: lapisan pendek selebar layar di tepi atas atau bawah, di luar feed. */
function hideBars(feed) {
  for (let node = feed; node && node !== document.body; node = node.parentElement) {
    for (const sibling of node.parentElement.children) {
      if (sibling === node) continue;
      const layer = visibleLayer(sibling);
      if (!layer) continue;
      const box = layer.getBoundingClientRect();
      if (box.height > BAR_MAX_HEIGHT || box.width < innerWidth * 0.9) continue;
      if (box.top <= EDGE || box.bottom >= innerHeight - EDGE) hideElement(layer);
    }
  }
}

/** Lembar promosi hanya berisi beberapa tombol; panel komentar berisi jauh lebih banyak. */
const isPromo = layer => layer.querySelectorAll('[role="button"]').length <= 6;
const hiddenPromos = new Set();

/**
 * Lembar "Get the full experience" disembunyikan selapis penuh, termasuk latar gelapnya. Panel
 * komentar untuk tamu juga memuat tombol "Buka aplikasi"; di sana hanya tombolnya yang hilang.
 */
function hideAppPrompts() {
  // Panel komentar mulai kosong lalu terisi, jadi penilaian awal bisa perlu dibatalkan.
  for (const layer of hiddenPromos) {
    if (layer.isConnected && isPromo(layer)) continue;
    layer.style.removeProperty('display');
    hiddenPromos.delete(layer);
  }
  for (const button of appPromptButtons()) {
    let layer = button;
    while (layer.parentElement !== document.body && !layer.parentElement.querySelector('video')) {
      layer = layer.parentElement;
    }
    if (layer.querySelector('video') || hiddenPromos.has(layer)) continue;
    if (isPromo(layer)) {
      hiddenPromos.add(layer);
      hideElement(layer);
    } else {
      hideElement(button);
    }
  }
}

/**
 * Lapisan yang menempel di layar dan memuat [el]. Navigasi bawah memakai elemen fixed berukuran 0,
 * jadi yang dikembalikan adalah isi terluarnya yang punya ukuran.
 */
function fixedLayer(el) {
  let sized = el;
  for (; el && el !== document.body; el = el.parentElement) {
    if (el.getBoundingClientRect().height > 0) sized = el;
    if (getComputedStyle(el).position === 'fixed') return sized;
  }
  return null;
}

/** Halaman profil tidak punya feed, jadi header dan ajakan aplikasinya dikenali dari lapisan `fixed`. */
function cleanProfilePage() {
  for (const button of document.querySelectorAll('[role="button"], a[href]')) {
    const box = button.getBoundingClientRect();
    const nearEdge = box.top < BAR_MAX_HEIGHT || box.bottom > innerHeight - BAR_MAX_HEIGHT;
    if (box.height === 0 || box.bottom < 0 || box.top > innerHeight || !nearEdge) continue;
    const bar = fixedLayer(button);
    if (!bar) continue;
    const size = bar.getBoundingClientRect();
    if (size.height <= BAR_MAX_HEIGHT && size.width >= innerWidth * 0.9) hideElement(bar);
  }
  for (const button of appPromptButtons()) {
    const layer = fixedLayer(button);
    hideElement(layer && isPromo(layer) ? layer : button);
  }
}

/** Baris kreator = [avatar][nama]; avatar adalah satu-satunya role=img berlabel kosong di dalam reel. */
function disarmCreators(feed) {
  for (const image of feed.querySelectorAll('[role="img"][aria-label=""]:not([data-drooll])')) {
    image.dataset.drooll = '1';
    const avatar = image.closest('[aria-label]:not([aria-label=""])');
    if (!avatar || avatar.querySelector('video')) continue;
    avatar.classList.add('drooll-profile');
    const name = avatar.nextElementSibling;
    if (name) name.classList.add('drooll-profile');
  }
}

/**
 * Komentator = pasangan tombol avatar (tanpa teks, label "Profil, NAMA") dan tombol bertuliskan NAMA.
 * Mencocokkan pasangannya tidak bergantung bahasa dan tidak mengenai tombol Balas atau Suka.
 *
 * Untuk akun yang masuk, komentar tampil sebagai layar penuh dan namanya menyatu dengan isi komentar, jadi di
 * sana avatar dikenali dari labelnya.
 */
function disarmCommenters() {
  const scope = commentsOpen ? '' : '[role="dialog"] ';
  const buttons = Array.from(document.querySelectorAll(`${scope}[role="button"][aria-label]`));
  const byText = new Map();
  for (const button of buttons) {
    const text = button.textContent.trim();
    if (!text) continue;
    if (!byText.has(text)) byText.set(text, []);
    byText.get(text).push(button);
  }
  for (const avatar of buttons) {
    if (avatar.dataset.drooll || avatar.textContent.trim() || !avatar.querySelector('img')) continue;
    const label = avatar.getAttribute('aria-label');
    if (commentsOpen && AVATAR_LABEL.test(label) && avatar.getBoundingClientRect().left < innerWidth / 4) {
      avatar.dataset.drooll = '1';
      avatar.classList.add('drooll-profile');
      continue;
    }
    for (const [name, matches] of byText) {
      if (!label.endsWith(name)) continue;
      avatar.dataset.drooll = '1';
      [avatar, ...matches].forEach(el => el.classList.add('drooll-profile'));
    }
  }
}

function disarmAudio(feed) {
  for (const el of feed.querySelectorAll('[role="button"][aria-label], [role="link"][aria-label]')) {
    if (AUDIO_LABEL.test(el.getAttribute('aria-label').trim()) && !el.querySelector('video')) {
      el.classList.add('drooll-inert');
    }
  }
}

/** Pembungkus feed aslinya putih dan sempat terlihat saat video berikutnya belum siap. */
function blackenBackdrop(feed) {
  for (let el = feed; el && el !== document.body; el = el.parentElement) el.classList.add('drooll-black');
}

// --- Layar yang sedang tampil ---------------------------------------------------------------
// Facebook mengganti layar tanpa mengubah URL, sehingga penjaga URL tidak melihatnya: beranda bisa muncul di
// alamat /reel/, dan untuk akun yang masuk komentar dibuka sebagai layar penuh yang menggantikan feed. Karena itu
// yang ditampilkan hanya layar yang dikenali. Sisanya, termasuk logo pembuka, tertutup hitam (lihat CSS) lalu
// ditinggalkan.
const OPENING_MS = 4000; // Layar yang dibuka lewat ketukan diberi waktu untuk terisi.
const STRAY_MS = 700; // Layar asing yang sudah terisi, misalnya beranda.
const STUCK_MS = 12000; // Halaman yang tidak pernah menampilkan apa pun.
const FILLED_BUTTONS = 6; // Kerangka halaman yang sedang dimuat berisi paling banyak empat tombol.
const BACK_MAX_WIDTH = 64; // Lebih lebar dari ini adalah logo "facebook" di beranda.
const COMPOSER = 'textarea, [contenteditable="true"], [role="textbox"], input:not([type]), input[type="text"]';
let feedSeen = false;
let feedShown = false;
let commentsOpen = false;
let tappedAt = -OPENING_MS;
let leaveAt = 0;
let leaveTimer = 0;

document.addEventListener('click', event => {
  if (event.isTrusted) tappedAt = performance.now();
}, true);

/** Tombol di sudut kiri atas layar, yaitu "Kembali" atau "Tutup". */
function cornerButton() {
  const button = document.elementFromPoint(26, 26)?.closest('[role="button"], button');
  return button && button.getBoundingClientRect().width <= BACK_MAX_WIDTH ? button : null;
}

const visibleComposers = () => Array.from(document.querySelectorAll(COMPOSER)).filter(isVisible);

/** Layar komentar: tombol kembali di sudut atas dan kolom tulis di bagian bawah. Beranda tidak punya keduanya. */
function isCommentScreen() {
  const composers = visibleComposers();
  if (!commentsOpen) return cornerButton() !== null && composers.some(el => el.getBoundingClientRect().bottom > innerHeight * 0.6);
  // Yang dibuka dari komentar (stiker, daftar reaksi, balasan) tidak selalu punya kolom tulis.
  return cornerButton() !== null || composers.length > 0;
}

/** Halamannya sudah berisi, dan isinya bukan feed yang masih menunggu video. */
function isFilled() {
  if (Array.from(document.querySelectorAll('[class*="snap"]')).some(el => snapsVertically(el) && isVisible(el))) return false;
  let count = 0;
  for (const button of document.querySelectorAll('[role="button"], [role="tab"], button, a[href]')) {
    const box = button.getBoundingClientRect();
    if (box.height > 0 && box.bottom > 0 && box.top < innerHeight && ++count >= FILLED_BUTTONS) return true;
  }
  return false;
}

function trackScreen(feed) {
  feedShown = feed !== null && isVisible(feed);
  commentsOpen = !feedShown && feedSeen && isCommentScreen();
  feedSeen ||= feedShown;
  const known = feedShown || commentsOpen ||
    (canOpenProfiles() && (isProfileUrl(location.href) || (feedSeen && cornerButton() !== null)));
  const filled = !known && isFilled();
  // Layar yang dibuka lewat ketukan masih kosong atau sudah punya tombol kembali; beranda tidak keduanya.
  const opening = !known && feedSeen && performance.now() - tappedAt < OPENING_MS && (!filled || cornerButton() !== null);
  const html = document.documentElement;
  html.toggleAttribute('data-drooll-video', feedShown);
  html.toggleAttribute('data-drooll-known', known || opening);
  if (known) {
    clearTimeout(leaveTimer);
    leaveTimer = leaveAt = 0;
    return;
  }
  const due = performance.now() + (opening ? OPENING_MS : filled ? STRAY_MS : STUCK_MS);
  if (leaveTimer && due >= leaveAt) return;
  clearTimeout(leaveTimer);
  leaveAt = due;
  leaveTimer = setTimeout(leaveStrangeScreen, due - performance.now());
}

function leaveStrangeScreen() {
  leaveTimer = 0;
  trackScreen(findFeed()); // Keadaannya bisa sudah berubah; bila belum, ini juga memasang percobaan berikutnya.
  if (!leaveTimer) return;
  // Halaman kosong di tab yang belum dibuka mungkin hanya sedang menunggu giliran.
  if (isSuspended() && !isFilled()) return;
  leaveForFeed('/home.php');
}

function closeScreen() {
  if (isProfileUrl(location.href)) return false;
  const dialog = Array.from(document.querySelectorAll(DEFAULT_MODALS)).filter(isVisible).pop();
  if (!dialog && (feedShown || !feedSeen)) return false;
  const corner = cornerButton();
  if (corner && (!dialog || dialog.contains(corner))) return tapOn(corner);
  return dialog ? tapBackdrop() : false;
}

/** Tombol cari di layar komentar menuju pencarian yang diblokir, dan letaknya di bawah tombol pengaturan aplikasi. */
function hideCommentSearch() {
  if (!cornerButton() || !visibleComposers().length) return;
  const button = document.elementFromPoint(innerWidth - 26, 26)?.closest('[role="button"], button');
  if (button && !/\p{L}/u.test(button.textContent)) button.classList.add('drooll-gone');
}

// --- Suara ----------------------------------------------------------------------------------
const turnSoundOn = soundStarter(() => Array.from(document.querySelectorAll('span')).find(
  el => el.childElementCount === 0 && UNMUTE_TEXT.test(el.textContent) && isVisible(el),
));
document.addEventListener('playing', turnSoundOn, true);

// --- Akses Profil ---------------------------------------------------------------------------
// Untuk tamu, Facebook tidak membuka profil dari reel; ia memunculkan ajakan memasang aplikasi yang
// kita sembunyikan. Navigasi ke /login selalu diblokir Android, yang lalu menampilkan petunjuk Mode Login.
const isLoggedIn = () => /(^|; )c_user=/.test(document.cookie);
document.addEventListener('click', event => {
  if (!event.isTrusted || !canOpenProfiles() || isLoggedIn()) return;
  if (event.target instanceof Element && event.target.closest('.drooll-profile')) location.href = '/login';
}, true);

install({
  hide: [
    // Header, navigasi bawah, dan lembar "Buka aplikasi" tidak punya selector stabil;
    // semuanya ditangani hideBars() dan hideAppPrompts() di atas.
    // Tautan yang membuka aplikasi lain
    'a[href^="intent:"]',
    'a[href^="market:"]',
    'a[href^="fb:"]',
    'a[href^="fb-messenger:"]',
    'a[href*="play.google.com"]',
    // Kolom pencarian
    '[role="search"]',
    'input[type="search"]',
    ...CALIBRATION.hide,
  ],
  inert: [
    '.drooll-inert',
    // Tautan dan hashtag di dalam keterangan video.
    'span[role="link"]',
    'a[href*="/hashtag/"]',
    // Tautan keluar
    'a[href*="//l.facebook.com"]',
    'a[href*="//lm.facebook.com"]',
    ...CALIBRATION.inert,
  ],
  profile: ['.drooll-profile', 'a[href*="/profile.php"]'],
  css: `
    /* Logo pembuka, header yang belum sempat dibersihkan, dan layar asing tidak pernah terlihat. */
    html:not([data-drooll-known]) > body { opacity: 0 !important; }
    .drooll-black { background: #000 !important; }
    /* Penggelapan otomatis WebView membalik ikon putih di atas video menjadi hitam; cukup panelnya yang digelapkan. */
    html[data-drooll-video] { color-scheme: only light !important; }
    html[data-drooll-video] [role="dialog"] { color-scheme: normal !important; }
    .drooll-gone { visibility: hidden !important; }
    /* Halaman setinggi layar tanpa video ("Tonton lebih banyak reel") berlatar abu-abu. */
    [style*="100 * var(--wbloks-dvh"][style*="background: rgb("] { background: #000 !important; }
  `,
  onBack: closeScreen,
  onMutate() {
    const feed = findFeed();
    if (feed) {
      // Sebelum tirainya dibuka oleh trackScreen().
      blackenBackdrop(feed);
      hideBars(feed);
      hideAppPrompts();
    }
    trackScreen(feed);
    turnSoundOn();
    if (isProfileUrl(location.href)) return cleanProfilePage();
    if (commentsOpen) {
      hideCommentSearch();
      disarmCommenters();
    }
    if (!feed) return; // Tanpa feed, batas antara elemen situs dan isi halaman belum bisa dipastikan.
    disarmCreators(feed);
    disarmAudio(feed);
    disarmCommenters();
  },
});
