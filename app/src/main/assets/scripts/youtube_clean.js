// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

// YouTube mobile web (m.youtube.com/shorts). Memakai nama custom element, yang stabil.

// === KALIBRASI ==============================================================================
// Hasil inspeksi chrome://inspect ditaruh di sini. Contoh: 'ytm-nama-elemen', '[aria-label="X"]'
const CALIBRATION = {
  hide: [], // disembunyikan
  inert: [], // tetap terlihat, tetapi tidak bisa diketuk
};
// ============================================================================================

// --- Perpindahan tab ------------------------------------------------------------------------
// Begitu tahu tabnya tersembunyi, YouTube membuang video yang sudah diunduh dan mengunduhnya lagi saat dibuka.
stayVisible();

// --- Suara ----------------------------------------------------------------------------------
// YouTube memulai Shorts dalam keadaan bisu, lalu membisukannya LAGI di setiap video berikutnya.
// Elemen <video>-nya dipakai ulang, jadi MutationObserver saja tidak melihat pergantian itu;
// event media-lah yang menandainya.
//
// Selama tabnya disiapkan di latar belakang isSuspended() bernilai true; suaranya baru dinyalakan saat dibuka.
// Gestur di dalam halaman hanya memberi kesempatan coba lagi.
const MAX_UNMUTE_TRIES = 5; // Per video, supaya tidak berebut tanpa akhir bila YouTube berkeras.
let unmuteSource = '';
let unmuteTries = 0;
let unmuteButtonClicked = false;

function keepUnmuted() {
  if (!wantsSound() || isSuspended()) return; // Tab lain atau aplikasi di latar belakang: jangan sentuh media.
  const video = document.querySelector('.html5-video-player video') || document.querySelector('video');
  if (!video) return;

  if (video.currentSrc !== unmuteSource) {
    unmuteSource = video.currentSrc;
    unmuteTries = 0;
  }
  if (video.muted && unmuteTries < MAX_UNMUTE_TRIES) {
    unmuteTries++;
    // Lewat API pemutar dulu, supaya status milik YouTube ikut berubah dan tombolnya hilang sendiri.
    const player = video.closest('.html5-video-player');
    if (player && typeof player.unMute === 'function') {
      player.unMute();
      player.setVolume(100);
    }
    video.muted = false;
    // Hanya di sini, bukan terus-menerus: YouTube menurunkan volume sendiri untuk meratakan kenyaringan.
    video.volume = 1.0;
  }

  const button = document.querySelector('.ytp-unmute');
  if (button && !unmuteButtonClicked && isVisible(button)) {
    unmuteButtonClicked = true;
    button.click();
  }
}

for (const type of ['loadeddata', 'playing', 'volumechange']) {
  document.addEventListener(type, keepUnmuted, true);
}
for (const type of ['touchstart', 'pointerdown', 'scroll']) {
  document.addEventListener(type, () => {
    unmuteTries = 0;
    keepUnmuted();
  }, { capture: true, passive: true });
}

// --- Penyiapan ------------------------------------------------------------------------------
// YouTube baru mengunduh video berikutnya setelah pengguna pernah pindah video, jadi geseran pertama selalu menunggu.
// Selama tabnya disiapkan, feed dimajukan satu video lebih dulu.
const PRELOAD_SECONDS = 1.5; // Lama video kedua berjalan sampai video ketiga sempat ikut terunduh.
let firstPath = null;

function advanceWhilePreparing() {
  if (firstPath !== null || settings().background !== true || !isWarmingUp()) return;
  const video = document.querySelector('.html5-video-player video');
  if (!video || video.currentTime === 0 || !document.getElementById('carousel-item-1')) return;
  firstPath = location.pathname;
  const target = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
  const swipe = [['touchstart', 0.7], ['touchmove', 0.5], ['touchmove', 0.3], ['touchend', 0.3]];
  for (const [type, y] of swipe) {
    const touch = new Touch({ identifier: 1, target, clientX: innerWidth / 2, clientY: innerHeight * y });
    const touches = type === 'touchend' ? [] : [touch];
    target.dispatchEvent(new TouchEvent(type, { bubbles: true, touches, targetTouches: touches, changedTouches: [touch] }));
  }
}
document.addEventListener('timeupdate', advanceWhilePreparing, true);

/** Dibaca Android untuk tahu kapan tab ini boleh ditidurkan. */
window.__droollPrepared = () => {
  const video = document.querySelector('.html5-video-player video');
  return firstPath !== null && location.pathname !== firstPath && video?.currentTime > PRELOAD_SECONDS;
};

// --- Tombol Back ----------------------------------------------------------------------------
/** Komentar, deskripsi, dan menu berlatar gelap; saat keyboard terbuka latarnya tertutup dan tersisa tombol tutup. */
function closePanel() {
  if (backdrop()?.closest('ytw-scrim')) return tapBackdrop();
  const close = Array.from(document.querySelectorAll('ytm-engagement-panel .close-button button')).filter(isVisible).pop();
  return close ? tapOn(close) : false;
}

// --- Ajakan membuka aplikasi ----------------------------------------------------------------
// Dialog "Dapatkan pengalaman terbaik" menghentikan videonya, jadi harus ditutup dan bukan sekadar disembunyikan.
// Komponennya juga dipakai untuk pesan lain; yang ini dikenali dari tautannya ke aplikasi YouTube.
const APP_DIALOG = 'yt-enforcement-message-view-model:has(a[href^="intent:"])';
const closedDialogs = new WeakSet();

function closeAppDialog() {
  const dialog = document.querySelector(APP_DIALOG);
  const button = dialog?.querySelector('.enforcementMessageViewModelDismissButton button');
  if (!button || closedDialogs.has(dialog)) return;
  closedDialogs.add(dialog);
  button.click();
}

install({
  hide: [
    // Header: logo, pencarian, menu akun. YouTube menyajikan dua varian secara acak (A/B test).
    'yt-top-bar-view-model',
    'ytm-mobile-topbar-renderer',
    'yt-searchbox',
    // Navigasi bawah
    'ytm-pivot-bar-renderer',
    // Promosi "Open App" / "Try Premium"
    'ytm-app-promo',
    'ytm-mealbar-promo-renderer',
    'ytm-upsell-dialog-renderer',
    'ytm-open-app-button',
    '.open-app-button',
    'a[href^="intent:"]',
    'a[href^="vnd.youtube:"]',
    // Ajakan mencari dan stiker belanja di atas video; keduanya menuju halaman yang diblokir.
    'yt-shorts-suggested-action-view-model',
    'yt-overlay-product-sticker',
    '.ytOverlayProductStickerHost', // Stiker afiliasi "Toko"; elemen luarnya juga dipakai stiker lain.
    '.ytReelMetapanelViewModelMetapanelItem:has(a[href^="/results"])',
    // Tombol "pakai suara ini"
    'pivot-button-view-model',
    ...CALIBRATION.hide,
  ],
  inert: [
    'yt-reel-sound-metadata-view-model',
    'a[href^="/hashtag/"]',
    'a[href^="/source/"]',
    'a[href^="/watch"]',
    'a[href^="/results"]',
    ...CALIBRATION.inert,
  ],
  profile: [
    'yt-reel-channel-bar-view-model yt-decorated-avatar-view-model',
    'yt-reel-channel-bar-view-model .ytReelChannelBarViewModelChannelName',
    'a[href*="/@"]',
    'a[href^="/channel/"]',
    'a[href^="/c/"]',
  ],
  css: `
    /* Tombol pemutar sebelum videonya siap; terlihat seperti macet. Tetap bisa diketuk. */
    .ytp-large-play-button { opacity: 0 !important; }
    .dialog-container:has(yt-enforcement-message-view-model a[href^="intent:"]) { opacity: 0 !important; }
    /* Menu titik tiga berada tepat di bawah tombol pengaturan aplikasi (38dp + jarak 8dp). */
    .reel-player-overlay-top-bar { margin-right: 46px !important; }
  `,
  onBack: closePanel,
  onMutate: () => {
    closeAppDialog();
    advanceWhilePreparing();
    keepUnmuted();
  },
});
