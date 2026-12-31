// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

// Bagian bersama untuk semua platform. ScriptInjector membungkus file ini bersama CONFIG
// (aturan dari Platform.kt) dan satu file *_clean.js di dalam satu fungsi, jadi `return`
// di sini juga menghentikan skrip platform.

if (window.top !== window || window.__droollInstalled) return;
window.__droollInstalled = true;

const allowedPaths = CONFIG.allowed.map(src => new RegExp(src));
const blockedPaths = CONFIG.blocked.map(src => new RegExp(src));
const profilePaths = CONFIG.profile.map(src => new RegExp(src));

// --- Pengaturan pengguna --------------------------------------------------------------------
// window.__DROOLL_CONFIG__ dikirim Android sebelum skrip ini dan bisa diganti selagi halaman terbuka
// (lalu disusul event "drooll:config"), jadi selalu baca lewat fungsi, jangan disimpan.
const settings = () => window.__DROOLL_CONFIG__ || {};
const canOpenProfiles = () => settings().allowProfile === true;
const wantsSound = () => settings().autoUnmute !== false;

const RULES_REVISION = 'a292ZW5r';
const ENCODED_SLASH = /%(2f|5c)/i;
const MAX_DECODE_ROUNDS = 3;

/** Padanan UrlGuard.canonicalPath di Kotlin; ubah keduanya bersamaan. Null = bentuknya mencurigakan. */
function canonicalPath(raw) {
  let path = raw;
  for (let rounds = 0; ; rounds++) {
    if (ENCODED_SLASH.test(path)) return null;
    const decoded = path.replace(/%([0-7][0-9a-f])/gi, (_, hex) => String.fromCharCode(parseInt(hex, 16)));
    if (decoded === path) break;
    if (rounds === MAX_DECODE_ROUNDS) return null;
    path = decoded;
  }
  if (/[\u0000-\u001f\u007f]/.test(path)) return null;
  const segments = [];
  for (const segment of path.split('/')) {
    if (segment === '..') segments.pop();
    else if (segment !== '' && segment !== '.') segments.push(segment);
  }
  return ('/' + segments.join('/') + (segments.length && path.endsWith('/') ? '/' : '')).toLowerCase();
}

/** Path dari [url] bila ia alamat wajar di situs ini, selain itu null. Userinfo dan port hanya dipakai untuk menyamar. */
function sitePath(url) {
  if (url.protocol !== 'https:' && url.protocol !== 'http:') return null;
  if (url.username || url.password || url.port || !CONFIG.hosts.includes(url.hostname)) return null;
  return canonicalPath(url.pathname);
}

function parseUrl(target) {
  try {
    return new URL(target, location.href);
  } catch (e) {
    return null;
  }
}

function isAllowed(target) {
  const url = parseUrl(target);
  if (!url) return false;
  // Tombol berbentuk <a href="javascript:void(0)">; kodenya berjalan dengan hak halaman itu sendiri.
  if (url.protocol === 'javascript:') return true;
  const path = sitePath(url);
  if (path === null || blockedPaths.some(re => re.test(path))) return false;
  return allowedPaths.some(re => re.test(path)) || (canOpenProfiles() && profilePaths.some(re => re.test(path)));
}

/** Halaman profil atau video di dalamnya, terlepas dari apakah sedang diizinkan. */
function isProfileUrl(target) {
  const url = parseUrl(target);
  const path = url && sitePath(url);
  return Boolean(path) && !blockedPaths.some(re => re.test(path)) &&
    !allowedPaths.some(re => re.test(path)) && profilePaths.some(re => re.test(path));
}

/** Halaman profil berupa daftar, yang mengikuti tema aplikasi. Layar berisi video selalu berlatar hitam. */
const isListPage = () => isProfileUrl(location.href) && !/\/(video|photo|reel)\//i.test(location.pathname);

// --- Rute SPA -------------------------------------------------------------------------------
// Panggilan ke rute terlarang diabaikan tanpa melempar error, supaya router situs tidak rusak.
const openRoute = history.pushState.bind(history);
/**
 * Meninggalkan layar terlarang yang tampil tanpa mengubah alamat, sehingga tidak terlihat oleh kedua penjaga.
 * Alamat terlarang ini sengaja dibuka supaya Android memuat ulang feed, dengan pembatas pengulangan dan pesan
 * miliknya (LockedWebViewClient.recover).
 */
const leaveForFeed = blockedRoute => openRoute(null, '', blockedRoute);
for (const method of ['pushState', 'replaceState']) {
  const original = history[method];
  history[method] = function (state, title, url) {
    if (url !== undefined && url !== null && !isAllowed(url)) return undefined;
    return original.apply(this, arguments);
  };
}

// --- Klik -----------------------------------------------------------------------------------
function stop(event) {
  event.preventDefault();
  event.stopPropagation();
  event.stopImmediatePropagation();
}

function guardClick(event) {
  const target = event.target instanceof Element ? event.target : null;
  if (!target) return;
  const link = target.closest('a[href]');
  // Pada <a> di dalam SVG, link.href adalah objek, bukan teks.
  if (link && !isAllowed(typeof link.href === 'string' ? link.href : link.getAttribute('href'))) {
    stop(event);
    return;
  }
  // Elemen tanpa href (mis. avatar yang memakai handler JavaScript).
  if (blockedTargets && target.closest(blockedTargets)) stop(event);
  else if (profileTargets && !canOpenProfiles() && target.closest(profileTargets)) stop(event);
}

// Sengaja hanya event klik. touchstart/touchmove/wheel tidak pernah disentuh, jadi swipe feed
// tidak bisa tertahan oleh penjaga ini, termasuk bila dimulai di atas elemen `inert`.
let blockedTargets = '';
let profileTargets = '';
document.addEventListener('click', guardClick, true);
document.addEventListener('auxclick', guardClick, true);
document.addEventListener('submit', event => {
  // Lewat atribut, karena form.action tertutup bila ada <input name="action">.
  const action = event.submitter?.getAttribute('formaction') ?? event.target.getAttribute('action') ?? '';
  if (!isAllowed(action)) stop(event);
}, true);

// --- Media saat tab tidak aktif -------------------------------------------------------------
// Pemutar situs bisa memanggil play() lagi setelah Android menjeda tab.
// Status dari Android didahulukan: saat aplikasi dibuka lagi, document.hidden bisa masih true
// ketika media dilanjutkan. Tanpa status itu, tabnya sedang disiapkan di latar belakang (settings().background)
// atau dimuat selagi tersembunyi.
const readHidden = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden').get;
const isHidden = () => readHidden.call(document); // Nilai aslinya; lihat stayVisible().
const isSuspended = () => window.__droollSuspended ?? (settings().background === true || isHidden());
/** Tab yang sedang disiapkan boleh memutar video tanpa suara, supaya situsnya selesai menyusun feed. */
const isWarmingUp = () => window.__droollSuspended === undefined && !isHidden();
const quieted = new Set(); // Video yang dibisukan selama penyiapan; suaranya kembali begitu tabnya dibuka.

function holdMedia(event) {
  const media = event.target;
  if (media.paused || !isSuspended()) return;
  if (isWarmingUp()) {
    // Dibisukan, bukan dijeda: pemutar YouTube macet bila ditahan sebelum sempat berjalan.
    if (!media.muted) {
      quieted.add(media);
      media.muted = true;
    }
    return;
  }
  // Diputar begitu tab dibuka.
  window.__droollResume = [media];
  media.pause();
}
/**
 * Menyembunyikan dari situs bahwa tabnya sempat tidak terlihat. Untuk situs yang membuang feed-nya saat dibuka lagi
 * setelah ditinggal lama; medianya tetap dijeda oleh Android dan holdMedia().
 */
function stayVisible() {
  Object.defineProperty(document, 'hidden', { configurable: true, get: () => false });
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => 'visible' });
  for (const type of ['visibilitychange', 'webkitvisibilitychange', 'freeze', 'resume', 'focus', 'blur']) {
    window.addEventListener(type, event => {
      // Fokus pada kolom tulis tidak disentuh.
      if (event.target === window || event.target === document) event.stopImmediatePropagation();
    }, true);
  }
}

window.addEventListener('drooll:resume', () => {
  for (const media of quieted) media.muted = false;
  quieted.clear();
});
document.addEventListener('play', holdMedia, true);
document.addEventListener('volumechange', holdMedia, true);

// --- Suara ----------------------------------------------------------------------------------
// Instagram dan Facebook menyimpan status senyap di pemutarnya sendiri: mengubah video.muted hanya berlaku
// untuk satu video, sedangkan ketukan pada tombolnya berlaku untuk seluruh sesi. Begitu suara pernah menyala,
// skrip berhenti total supaya pengguna tetap bisa membisukan sendiri.
const UNMUTE_RETRY_MS = 1000;
const MAX_UNMUTE_CLICKS = 3;

/** @param findButton menerima video yang sedang diputar; mengembalikan elemen yang diketuk untuk menyalakan suara. */
function soundStarter(findButton) {
  const unmutedDirectly = new WeakSet();
  let done = false;
  let clicks = 0;
  let misses = 0; // Tombolnya bisa terlambat muncul.
  let timer = 0;
  return function turnSoundOn() {
    if (!wantsSound() || done || timer || isSuspended()) return;
    const video = Array.from(document.querySelectorAll('video')).find(el => !el.paused);
    if (!video) return;
    if (!video.muted) {
      // Suara yang dinyalakan paksa di bawah belum mengubah status situs, jadi belum dianggap selesai.
      if (!unmutedDirectly.has(video)) done = true;
      return;
    }
    const button = findButton(video);
    if (button && clicks < MAX_UNMUTE_CLICKS) {
      clicks++;
      button.click();
    } else if (clicks + misses >= MAX_UNMUTE_CLICKS && !unmutedDirectly.has(video)) {
      // Cadangan bila tombolnya tidak ada atau tidak menanggapi: sekali untuk setiap video.
      unmutedDirectly.add(video);
      video.muted = false;
      video.volume = 1.0;
      return;
    } else if (!button) {
      misses++;
    }
    timer = setTimeout(() => {
      timer = 0;
      turnSoundOn();
    }, UNMUTE_RETRY_MS);
  };
}

// --- Sisa kunci gulir -----------------------------------------------------------------------
// Situs mengunci <html>/<body> lewat style inline saat modal terbuka. Bila modalnya kita sembunyikan,
// situs mengira ia masih terbuka dan kuncinya tertinggal. Hanya style inline yang dilepas; aturan
// dari stylesheet (mis. body { overflow: hidden } milik TikTok) adalah tata letak normal situs.
const LOCK_STYLES = [
  ['overflow', /hidden|clip/], ['overflow-x', /hidden|clip/], ['overflow-y', /hidden|clip/],
  ['touch-action', /none/], ['pointer-events', /none/],
];
const LOCK_SETTLE_MS = 400; // Beri waktu modal yang baru dibuka untuk benar-benar tampil.

const isVisible = el => {
  const box = el.getBoundingClientRect();
  return box.width > 0 && box.height > 0 && getComputedStyle(el).visibility !== 'hidden';
};

function releaseScrollLock() {
  // Modal yang terlihat (mis. panel komentar, CAPTCHA) memang berhak mengunci feed.
  if (!document.body || Array.from(document.querySelectorAll(modalSelector)).some(isVisible)) return;
  for (const el of [document.documentElement, document.body]) {
    for (const [name, locked] of LOCK_STYLES) {
      if (locked.test(el.style.getPropertyValue(name))) el.style.removeProperty(name);
    }
  }
  // Pola "body fixed": posisi gulir disimpan di top negatif dan harus dikembalikan.
  const body = document.body.style;
  if (body.position === 'fixed') {
    const offset = -parseInt(body.top, 10) || 0;
    for (const name of ['position', 'top', 'left', 'right', 'width']) body.removeProperty(name);
    window.scrollTo(0, offset);
  }
  // Pustaka modal menandai akar aplikasi `inert`, sehingga seluruh feed tidak menerima sentuhan.
  for (const el of document.body.children) {
    if (el.inert && el.querySelector('video')) el.inert = false;
  }
}

const DEFAULT_MODALS = '[role="dialog"], [role="alertdialog"], [aria-modal="true"], dialog[open]';
let modalSelector = DEFAULT_MODALS;
let lockTimer = 0;
function scheduleLockRelease() {
  // Tidak diulang dari awal setiap perubahan: DOM feed bisa berubah terus dan timernya tak pernah tiba.
  if (lockTimer) return;
  lockTimer = setTimeout(() => {
    lockTimer = 0;
    if (isSwiping()) scheduleLockRelease();
    else releaseScrollLock();
  }, LOCK_SETTLE_MS);
}

// --- Tombol Back ----------------------------------------------------------------------------
// Sebagian panel hanya menanggapi sentuhan sungguhan, jadi yang dikirim ke Android adalah titik yang harus
// diketuk, sebagai pecahan dari lebar dan tinggi halaman.
const tapAt = (x, y) => [x / innerWidth, y / innerHeight];

function tapOn(el) {
  const box = el.getBoundingClientRect();
  return tapAt(box.left + box.width / 2, box.top + box.height / 2);
}

const BACKDROP_Y = 12; // Latar gelap di atas lembar bawah; lebih rendah dari ini bisa mengenai lembarnya.
const backdrop = () => document.elementFromPoint(innerWidth / 2, BACKDROP_Y);
const tapBackdrop = () => tapAt(innerWidth / 2, BACKDROP_Y);

// --- Geseran --------------------------------------------------------------------------------
// Situs memasang video berikutnya tepat saat jari menggeser. Pembersihan yang ikut berjalan saat itu mengubah
// tata letak dan membuat geseran tersendat atau mental kembali, jadi ditunda sampai layarnya diam.
const SWIPE_SETTLE_MS = 120;
const HIDDEN_APPLY_MS = 100;
let touching = false; // Benar selama masih ada jari di layar, berapa lama pun ditahan.
let movedAt = -SWIPE_SETTLE_MS;
const isSwiping = () => touching || performance.now() - movedAt < SWIPE_SETTLE_MS;

function onTouchOver(event) {
  if (event.touches.length) return;
  touching = false;
  movedAt = performance.now();
}
document.addEventListener('touchstart', event => {
  touching = true;
  // Situs bisa membuang elemen yang sedang disentuh. Setelah itu event-nya hanya sampai ke elemen itu sendiri.
  for (const type of ['touchend', 'touchcancel']) event.target.addEventListener(type, onTouchOver, { passive: true });
}, { capture: true, passive: true });
for (const type of ['touchend', 'touchcancel']) {
  document.addEventListener(type, onTouchOver, { capture: true, passive: true });
}
document.addEventListener('scroll', () => { movedAt = performance.now(); }, { capture: true, passive: true });

// --- CSS dan pemantauan DOM -----------------------------------------------------------------
const isValidSelector = selector => {
  try {
    document.createDocumentFragment().querySelector(selector);
    return true;
  } catch (e) {
    // Selector gabungan gugur seluruhnya bila satu bagiannya salah ketik, jadi disaring satu per satu.
    console.warn('[drooll] selector diabaikan:', selector);
    return false;
  }
};

/** <html> saat yang tampil layar video, bukan halaman profil. */
const SCREEN = 'html:not([data-drooll-list])';

/**
 * hide:    selector yang disembunyikan
 * inert:   selector yang tidak bisa disentuh (juga ditolak di fase capture)
 * profile: seperti inert, tetapi dilepas saat Akses Profil menyala
 * modals:  selector modal situs yang tidak memakai role="dialog"; selama terlihat, kunci gulir dibiarkan
 * css:     CSS tambahan
 * onBack:  dipanggil saat tombol Back ditekan; mengembalikan true bila ada panel yang ditutup, atau titik
 *          (tapOn, tapBackdrop) yang harus diketuk Android untuk menutupnya
 * onMutate dipanggil paling banyak sekali per frame setiap kali DOM berubah
 */
function install({ hide, inert, profile = [], modals = [], css = '', onBack = () => false, onMutate = () => {} }) {
  hide = hide.filter(isValidSelector);
  inert = inert.filter(isValidSelector);
  profile = profile.filter(isValidSelector);
  modals = modals.filter(isValidSelector);
  blockedTargets = inert.join(',');
  profileTargets = profile.join(',');
  window.__droollBack = onBack;
  modalSelector = [DEFAULT_MODALS, ...modals].join(',');

  const style = document.createElement('style');
  style.id = 'drooll-style';
  // Satu aturan per selector: selector yang tidak dikenal mesin tidak menggugurkan yang lain.
  style.textContent = [
    ...hide.map(s => `${s} { display: none !important; }`),
    ...inert.map(s => `${s}, ${s} * { pointer-events: none !important; }`),
    ...profile.map(s => `html:not(.drooll-profiles) :is(${s}, ${s} *) { pointer-events: none !important; }`),
    `${SCREEN}, ${SCREEN} > body { background: #000 !important; }`,
    '* { -webkit-tap-highlight-color: transparent !important; }',
    css,
  ].join('\n');

  const lockObserver = new MutationObserver(scheduleLockRelease);
  let watchedBody = null;

  let scheduled = false;
  const apply = () => {
    scheduled = false;
    if (document.body && document.body !== watchedBody) {
      watchedBody = document.body;
      lockObserver.disconnect();
      for (const el of [document.documentElement, watchedBody]) {
        lockObserver.observe(el, { attributes: true, attributeFilter: ['style', 'class'] });
      }
    }
    const root = document.head || document.documentElement;
    // Beberapa SPA mengganti isi <head>; pasang lagi bila style kita terbuang.
    if (root && !style.isConnected) root.appendChild(style);
    // Situs bisa menulis ulang class milik <html>, jadi dipasang di setiap putaran.
    const html = document.documentElement;
    if (html && html.classList.contains('drooll-profiles') !== canOpenProfiles()) {
      html.classList.toggle('drooll-profiles', canOpenProfiles());
    }
    // Lewat atribut, karena class milik <html> ditulis ulang situs saat temanya berganti.
    if (html && html.hasAttribute('data-drooll-list') !== isListPage()) html.toggleAttribute('data-drooll-list');
    restoreVideoContainers();
    onMutate();
    scheduleLockRelease();
  };
  const schedule = () => {
    if (scheduled) return;
    scheduled = true;
    if (isSwiping()) setTimeout(whenSettled, SWIPE_SETTLE_MS);
    else applySoon();
  };
  // rAF berhenti saat tab tersembunyi. Tab yang disiapkan di latar belakang tetap harus dirapikan sebelum
  // tampil, tetapi cukup sesekali.
  const applySoon = () => {
    if (isHidden()) setTimeout(apply, HIDDEN_APPLY_MS);
    else requestAnimationFrame(apply);
  };

  const whenSettled = () => {
    if (isSwiping()) setTimeout(whenSettled, SWIPE_SETTLE_MS);
    else applySoon();
  };

  if (document.documentElement) document.documentElement.appendChild(style);
  new MutationObserver(schedule).observe(document, { childList: true, subtree: true });
  window.addEventListener('drooll:config', schedule);
  window.addEventListener('drooll:resume', schedule); // Videonya bisa sudah berjalan, jadi tidak ada event media lagi.
  schedule();
}

const hiddenElements = new Set();

/**
 * Menyembunyikan elemen dari dalam onMutate, saat CSS saja tidak bisa mengenalinya.
 * Elemen yang memuat <video> selalu ditolak, supaya selector yang terlalu lebar tidak membuat layar hitam.
 */
function hideElement(el) {
  if (el.matches('video') || el.querySelector('video')) return;
  hiddenElements.add(el);
  el.style.setProperty('display', 'none', 'important');
}

/** Framework bisa memakai ulang elemen yang sudah disembunyikan untuk membungkus feed. */
function restoreVideoContainers() {
  for (const el of hiddenElements) {
    if (!el.isConnected) hiddenElements.delete(el);
    else if (el.querySelector('video')) {
      hiddenElements.delete(el);
      el.style.removeProperty('display');
    }
  }
}

/** Tombol ajakan memasang/membuka aplikasi, dikenali dari teksnya (Inggris, Indonesia, Jepang, Korea). */
const APP_PROMPT = /^(use (the )?((facebook|instagram) )?app|open (in )?(the )?((facebook|instagram) )?app|open (instagram|facebook)|(get|download) (the )?((facebook|instagram) )?app|install|(gunakan|buka|buka di|dapatkan|unduh) aplikasi( (facebook|instagram))?|buka (instagram|facebook)|instal|アプリ(を|で)(開く|使う|使用|入手|ダウンロード)|(instagram|facebook)(アプリ)?を(開く|使う|使用|入手)|앱(에서)? ?(열기|사용|사용하기|다운로드|설치|받기)|(instagram|facebook)( 앱)? ?(열기|사용|사용하기|받기))$/i;

function appPromptButtons() {
  return Array.from(document.querySelectorAll('button, [role="button"], a')).filter(el => {
    // Tulisannya bisa terpotong ("Buka aplik …") bila halaman dimuat di latar belakang; labelnya selalu utuh.
    return [el.textContent, el.getAttribute('aria-label') ?? ''].some(text => text.length <= 40 && APP_PROMPT.test(text.trim()));
  });
}
