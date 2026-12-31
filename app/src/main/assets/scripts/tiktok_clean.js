// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

// TikTok mobile web. Atribut data-e2e dan sufiks nama komponen ("--DivHeaderContainer") jauh
// lebih stabil daripada hash class css-xxxx yang berubah setiap rilis.

// === KALIBRASI ==============================================================================
// Hasil inspeksi chrome://inspect ditaruh di sini. Contoh: '[data-e2e="nama"]', '[class*="DivNama"]'
const CALIBRATION = {
  hide: [], // disembunyikan
  inert: [], // tetap terlihat, tetapi tidak bisa diketuk
  modals: [], // modal yang harus tetap bisa dipakai; feed boleh terkunci selama ia terlihat
};
// ============================================================================================

// --- Eksperimen "Buka TikTok" ----------------------------------------------------------------
// TikTok membagikan eksperimen lewat data awal halaman, yang dibaca dengan JSON.parse, jadi diubah di sana:
// - for_you_page_cta_enhancement selain v0/v1 membelokkan ketukan komentar, avatar, dan keterangan ke ajakan
//   "Buka TikTok", juga untuk akun yang sudah masuk. Isinya video_limit: 2 pun menghentikan feed tamu di video ke-2.
// - fyp_reduce berefek sama; tanpa nilainya, TikTok memakai perilaku biasa.
// - non_logged_in_comments: v2 membuka panel komentar yang sama untuk tamu.
// Bila namanya berubah, tidak ada yang ditambal dan ajakan itu kembali muncul.
const CTA_KEY = 'for_you_page_cta_enhancement';
const parseJson = JSON.parse;
function dropAppPrompts(node) {
  if (!node || typeof node !== 'object') return;
  const test = node[CTA_KEY];
  if (test && typeof test === 'object') {
    test.vid = 'v0';
    if (test.video_limit > 0) test.video_limit = Number.MAX_SAFE_INTEGER;
    delete node.fyp_reduce;
    node.non_logged_in_comments = { vid: 'v2' };
  }
  for (const key in node) dropAppPrompts(node[key]);
}
JSON.parse = function (text) {
  const value = parseJson.apply(this, arguments);
  learnVideos(value);
  if (typeof text === 'string' && text.includes(CTA_KEY)) {
    try {
      dropAppPrompts(value);
    } catch (e) {
      console.warn('[drooll] eksperimen tidak ditambal:', e);
    }
  }
  return value;
};

// --- Video berikutnya -----------------------------------------------------------------------
// TikTok baru mengunduh video tepat saat digeser. Daftarnya sudah diterima jauh sebelum itu, dan TikTok selalu memilih
// kualitas yang sama, jadi video berikutnya diunduh lebih dulu ke cache browser.
// Bila slide atau kualitasnya tidak dikenali, tidak ada yang diunduh dan TikTok berjalan seperti biasa.
const VIDEO_PATH = /^\/video\//;
const MAX_PRELOAD_BYTES = 6e6; // Video panjang tidak diunduh utuh sebelum pasti ditonton.
const BUFFER_AHEAD_SECONDS = 4; // Video yang sedang ditonton selalu didahulukan.
const MAX_KNOWN_VIDEOS = 200;
const siteFetch = window.fetch;
const videosByCover = new Map(); // Nama berkas sampul -> pilihan kualitas videonya.
const requestedVideos = new Set();
const preloadedVideos = new Map(); // Path -> alamat lengkap yang dipakai mengunduh.
let quality = null; // Kualitas yang terakhir dipilih TikTok.
let videoOptions = null; // Cara TikTok memintanya; cache membedakan permintaan dengan dan tanpa cookie.

const pathOf = url => parseUrl(url)?.pathname ?? '';
const coverName = url => pathOf(url).split('/').pop().split('~')[0];

function learnVideos(data) {
  if (!Array.isArray(data?.itemList)) return;
  for (const { video } of data.itemList) {
    if (!video) continue;
    const choices = (video.bitrateInfo ?? [])
      .map(({ GearName, PlayAddr }) => ({ quality: GearName, url: PlayAddr?.UrlList?.[0], bytes: Number(PlayAddr?.DataSize) }))
      .filter(choice => typeof choice.url === 'string');
    quality = choices.find(choice => requestedVideos.has(pathOf(choice.url)))?.quality ?? quality;
    const name = coverName(video.cover ?? '');
    if (name && choices.length) videosByCover.set(name, choices);
  }
  while (videosByCover.size > MAX_KNOWN_VIDEOS) videosByCover.delete(videosByCover.keys().next().value);
}

const readJson = Response.prototype.json;
Response.prototype.json = function () {
  const result = readJson.call(this);
  result.then(learnVideos).catch(() => {}); // Kegagalannya tetap diterima situs lewat result.
  return result;
};

window.fetch = function (input, options) {
  const path = pathOf(input?.url ?? input);
  if (VIDEO_PATH.test(path)) {
    const { mode, credentials, referrerPolicy } = new Request(input, options);
    videoOptions = { mode, credentials, referrerPolicy };
    requestedVideos.add(path);
    for (const choices of videosByCover.values()) {
      quality = choices.find(choice => pathOf(choice.url) === path)?.quality ?? quality;
    }
    // Berkas yang sama bisa datang dengan tanda tangan lain di alamatnya, dan cache menganggapnya berbeda.
    const preloaded = preloadedVideos.get(path);
    if (preloaded) return siteFetch.call(this, input instanceof Request ? new Request(preloaded, input) : preloaded, options);
  }
  return siteFetch.apply(this, arguments);
};

function preloadNextVideo(event) {
  const playing = event.target;
  if (!videoOptions || isSuspended() || isSwiping() || navigator.connection?.saveData) return;
  if (!(playing instanceof HTMLVideoElement) || playing.paused || !playing.buffered.length) return;
  const ahead = playing.buffered.end(playing.buffered.length - 1) - playing.currentTime;
  if (ahead < Math.min(BUFFER_AHEAD_SECONDS, playing.duration - playing.currentTime - 0.5)) return;

  const cover = document.querySelector('.swiper-slide-next img');
  const choices = cover && videosByCover.get(coverName(cover.src));
  const next = choices && (choices.length === 1 ? choices[0] : choices.find(choice => choice.quality === quality));
  if (!next || !(next.bytes <= MAX_PRELOAD_BYTES) || requestedVideos.has(pathOf(next.url))) return;
  requestedVideos.add(pathOf(next.url));
  preloadedVideos.set(pathOf(next.url), next.url);
  siteFetch(next.url, { ...videoOptions, priority: 'low' }).then(response => response.blob())
    .catch(() => preloadedVideos.delete(pathOf(next.url)));
}
document.addEventListener('timeupdate', preloadNextVideo, true);

// --- Ajakan "Buka TikTok" -------------------------------------------------------------------
// Menyembunyikan saja tidak cukup: bagi TikTok dialog itu masih terbuka, dan latar gelapnya
// tertinggal di atas feed. Dialog harus ditutup lewat tombolnya sendiri.
const CTA_DIALOG = '#cta-bottom-dialog, [class*="DivModalContainer"]:has([data-e2e="fyp-launch-popup"], [data-e2e="bottom-cta-container"])';
const LOGIN_TEXT = /log ?in|sign ?up|masuk|daftar|ログイン|登録|로그인|가입/i;
const CLOSE_RETRY_MS = 1000;
let lastClose = 0;

function closeAppPrompt() {
  // Halaman video dari profil: "Tonton video ini di TikTok" menjeda video sampai "Lanjutkan di web" ditekan.
  const stay = document.querySelector('[data-e2e="launch-popup-close"]');
  if (stay && Date.now() - lastClose >= CLOSE_RETRY_MS) {
    lastClose = Date.now();
    stay.click();
    return;
  }
  const cancel = document.querySelector('button[data-e2e="bottom-cta-cancel-btn"]');
  const dialog = document.querySelector(CTA_DIALOG) || cancel;
  if (!dialog || Date.now() - lastClose < CLOSE_RETRY_MS) return;

  // Di sebagian varian tombol "Nanti saja" berganti menjadi "Log masuk" dan membuka halaman login.
  const needsLogin = cancel !== null && LOGIN_TEXT.test(cancel.textContent);
  const close = dialog.querySelector('[class*="DivCloseWrapper"]') || (needsLogin ? null : cancel);
  if (!close) return;
  lastClose = Date.now();
  close.click();
  // Muncul karena pengguna mengetuk fitur khusus akun (mis. komentar). Navigasi ini selalu
  // diblokir Android, yang lalu menampilkan petunjuk Mode Login.
  if (needsLogin && !openingProfile && navigator.userActivation?.isActive) location.href = '/login';
}

// --- Panel komentar -------------------------------------------------------------------------
// Semua lembar bawah TikTok (komentar, pilihan balasan) bersusunan sama: latar gelap dan isinya bersebelahan.
const SHEET = '[class*="DivContainer"]:has(> [class*="DivMask"]):has(> [class*="DivBodyWrapper"])';

/** Tombol Back menutup lembar teratas, seperti di aplikasi TikTok. */
function closeSheet() {
  const stay = document.querySelector('[class*="DivLeaveModalContainer"] [class*="DivCancelButton"]');
  if (stay && isVisible(stay)) {
    stay.click();
    return true;
  }
  const sheet = Array.from(document.querySelectorAll(SHEET)).filter(isVisible).pop();
  if (!sheet) return false;
  const close = sheet.querySelector(':scope > [class*="DivBodyWrapper"] > [class*="DivCloseWrapper"]');
  (close || sheet.querySelector(':scope > [class*="DivMask"]')).click();
  return true;
}

// --- Akses Profil ---------------------------------------------------------------------------
// Untuk tamu, TikTok membatalkan ketukan pada avatar dan nama lalu menampilkan ajakan "Buka TikTok".
// Bila alamat belum berubah sesaat setelah ketukan, profilnya dibuka langsung lewat tautannya.
// Tautan video di halaman profil malah diberi pointer-events: none, sehingga yang terketuk pembungkusnya.
const PROFILE_FALLBACK_MS = 400;
let openingProfile = false;
function tappedLink(target) {
  const link = target.closest('a[href]');
  if (link) return link;
  const disabled = target.querySelectorAll('a[href*="/video/"][style*="pointer-events: none"]');
  return disabled.length === 1 ? disabled[0] : null; // Lebih dari satu berarti yang terketuk ruang kosong.
}

window.addEventListener('click', event => {
  if (!event.isTrusted || !canOpenProfiles() || !(event.target instanceof Element)) return;
  const link = tappedLink(event.target);
  if (!link || !isProfileUrl(link.href)) return;
  const before = location.href;
  const target = link.href;
  openingProfile = true;
  setTimeout(() => {
    openingProfile = false;
    if (location.href === before) location.assign(target);
  }, PROFILE_FALLBACK_MS);
}, true);

install({
  hide: [
    // Header: "Open app", menu, pencarian
    '[class*="DivHeaderContainer"]',
    '[class*="DivOpenTikTokButtonWrapper"]',
    '[data-e2e="view-nav-arrow"]',
    // Navigasi bawah
    '[class*="FooterRoot"]',
    '[class*="FooterWrapper"]', // Kerangka yang tampil sebelum feed siap.
    // Modal dan banner "Open TikTok"
    '#cta-bottom-dialog',
    // Layar loading antarhalaman. Navigasi keluar feed selalu dibatalkan, jadi lapisan ini akan
    // menggantung selamanya dan menelan semua sentuhan.
    '#navigation-loading',
    '[data-e2e="fyp-popup-mask-host"]',
    '[data-e2e="fyp-launch-popup"]',
    '[data-e2e="bottom-cta-container"]',
    '[class*="DivModalContainer"]:has([data-e2e="fyp-launch-popup"], [data-e2e="bottom-cta-container"])',
    '[class*="ButtonCTAOpenApp"]',
    '.smart-kap-popup__confirm',
    // Halaman video yang dibuka dari profil: header, banner aplikasi, pencarian, dan video kreator lain
    '[data-e2e="top-banner"]',
    '[data-e2e="bottom-banner"]',
    '.launch-popup-sheet-host',
    '[class*="--DivCamera"]', // Tombol melayang "Tonton di TikTok".
    '[data-e2e="search-after-view-banner"]',
    'div:has(> div > [class*="DivWrapper"] > [data-e2e="recommend-list-tab-container"])',
    ...CALIBRATION.hide,
  ],
  inert: [
    '[data-e2e="music-cover"]',
    '[data-e2e="video-music-icon"]',
    '[data-e2e="music-name"]',
    'a[href*="/tag/"]',
    'a[href*="/music/"]',
    'a[href*="/search"]',
    ...CALIBRATION.inert,
  ],
  profile: [
    '[data-e2e="video-author-avatar"]',
    '[data-e2e="video-username"]',
    'a[href*="/@"]',
  ],
  modals: ['[class*="DivModalContainer"]', '[class*="captcha" i]', SHEET, ...CALIBRATION.modals],
  onBack: closeSheet,
  css: `
    html > body:has(#video-card-normal), .layout-box:has(#video-card-normal) { background: #000 !important; }
    /* Konfirmasi "buang komentar yang belum dikirim?" dari TikTok tertutup panel komentarnya sendiri. */
    [class*="DivModalContainer"]:has([class*="DivLeaveModalContainer"]) { z-index: 2147483000 !important; }
    /* TikTok menyisakan 49px untuk navigasi bawah yang sudah kita sembunyikan. */
    [class*="DivFixedPageContainer"] > [class*="DivFlex1"] { height: 100% !important; max-height: none !important; }
  `,
  onMutate: closeAppPrompt,
});
