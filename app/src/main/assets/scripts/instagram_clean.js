// Drooll - https://github.com/hanifaufapc/drooll
// Hak Cipta (C) 2026 kovenk
// SPDX-License-Identifier: MIT

// Instagram mobile web. Nama class-nya acak, jadi pengenalan memakai href, aria-label, dan role.

// === KALIBRASI ==============================================================================
// Hasil inspeksi chrome://inspect ditaruh di sini. Contoh: 'svg[aria-label="X"]', 'a[href="/x/"]'
// Label di bawah dicocokkan persis, tanpa membedakan huruf besar. Tambahkan bahasa lain bila perlu.
const CALIBRATION = {
  hide: [], // disembunyikan
  inert: [], // tetap terlihat, tetapi tidak bisa diketuk
};
/** Ikon baris navigasi bawah dan header. Jangan masukkan "Kembali"/"Tutup": panel komentar memakainya. */
const NAV_LABELS = [
  'Home', 'Beranda', 'Explore', 'Jelajahi', 'Search', 'Cari', 'Search and explore', 'Cari dan jelajahi',
  'Direct', 'Messenger', 'Messages', 'Pesan', 'New post', 'Postingan baru', 'Create', 'Buat',
  'Notifications', 'Notifikasi', 'Activity', 'Aktivitas', 'Camera', 'Kamera', 'New reel', 'Reel baru',
  'Settings', 'Pengaturan', 'Threads',
  // Muncul bila Region Feed diatur ke Jepang atau Korea.
  'ホーム', '発見', '検索', 'ダイレクト', 'メッセージ', '新規投稿', '作成', 'お知らせ', 'カメラ', '設定',
  '홈', '탐색', '탐색 탭', '검색', '메시지', '새로운 게시물', '만들기', '알림', '카메라', '설정',
];
/** Tombol di atas video yang membawa pengguna atau tautannya keluar dari feed. */
const EXIT_LABELS = [
  'Share', 'Bagikan', 'Share post', 'Bagikan postingan', 'Send', 'Kirim', 'Send message', 'Kirim pesan',
  'Repost', 'Posting ulang', 'Audio', 'Use audio', 'Gunakan audio',
  'シェア', 'シェアする', '投稿をシェア', '送信', '再投稿', '音源', '공유', '공유하기', '보내기', '리포스트', '오디오',
];
// ============================================================================================

const FEED_LINK = /^\/reels\/?$/;
const BAR_MAX_HEIGHT = 120;
const EDGE = 24;

// Satu selector pendek lalu dicocokkan lewat Set: selector berisi ratusan label terlalu berat untuk setiap perubahan DOM.
const LABELED = 'svg[aria-label], [role="button"][aria-label], button[aria-label]';
const navLabels = new Set(NAV_LABELS.map(label => label.toLowerCase()));
const exitLabels = new Set(EXIT_LABELS.map(label => label.toLowerCase()));
const iconsLabeled = labels =>
  Array.from(document.querySelectorAll(LABELED)).filter(el => labels.has(el.getAttribute('aria-label').toLowerCase()));
const inDialog = el => el.closest('[role="dialog"], [aria-modal="true"]') !== null;

/** Baris navigasi = leluhur terkecil yang memuat ikon Beranda sekaligus Explore atau Direct. */
function hideNavigation() {
  for (const home of document.querySelectorAll('a[href="/"]')) {
    let node = home.parentElement;
    while (node && node !== document.body) {
      if (node.querySelector('video')) break; // Terlalu tinggi: ini sudah mencakup feed.
      if (node.querySelector('a[href^="/explore"], a[href^="/direct"]')) {
        // Naik sampai pembungkus fixed/sticky supaya tidak tersisa ruang kosong.
        let bar = node;
        for (let up = node; up && up !== document.body && !up.querySelector('video'); up = up.parentElement) {
          const position = getComputedStyle(up).position;
          if (position === 'fixed' || position === 'sticky') bar = up;
        }
        hideElement(bar);
        break;
      }
      node = node.parentElement;
    }
  }
}

/**
 * Cadangan bila href navigasi berubah: mulai dari ikonnya, naik ke pembungkus terbesar yang masih
 * berupa bilah pendek selebar layar di tepi atas atau bawah. Tanpa bilah seperti itu (header yang
 * melayang di atas video), hanya tombolnya yang disembunyikan.
 */
function hideBarsByIcon() {
  for (const icon of iconsLabeled(navLabels)) {
    if (inDialog(icon) || !isVisible(icon)) continue;
    let bar = null;
    for (let up = icon; up && up !== document.body && !up.querySelector('video'); up = up.parentElement) {
      const box = up.getBoundingClientRect();
      if (box.height > BAR_MAX_HEIGHT) break;
      const atEdge = box.top <= EDGE || box.bottom >= innerHeight - EDGE;
      if (atEdge && box.width >= innerWidth * 0.9) bar = up;
    }
    hideElement(bar || icon.closest('a, button, [role="button"]') || icon);
  }
}

/**
 * Penggulir feed berhenti 45px di atas tepi bawah, tempat menu Instagram yang sudah disembunyikan.
 * Ditandai lewat atribut, bukan class, karena class-nya ditulis ulang oleh React.
 */
let feedScroller = null;
function fillScreen() {
  if (feedScroller && feedScroller.isConnected) return;
  if (!/^\/reels(\/|$)/.test(location.pathname)) return;
  for (let up = document.querySelector('video'); up && up !== document.body; up = up.parentElement) {
    const style = getComputedStyle(up);
    if (style.position !== 'fixed' || !/auto|scroll/.test(style.overflowY)) continue;
    up.setAttribute('data-drooll-feed', '');
    feedScroller = up;
    window.dispatchEvent(new Event('resize')); // Tinggi tiap video dihitung sekali; minta Instagram mengukurnya lagi.
    return;
  }
}

/** Banner "Use the App" / "Open Instagram". */
function hideAppPrompts() {
  for (const el of appPromptButtons()) {
    let box = el;
    for (let up = el; up && up !== document.body && !up.querySelector('video'); up = up.parentElement) {
      const position = getComputedStyle(up).position;
      if (up.getAttribute('role') === 'dialog' || position === 'fixed' || position === 'sticky') box = up;
    }
    hideElement(box);
  }
}

/** Avatar, username, audio, dan hashtag: setiap tautan internal yang keluar dari feed. */
function disarmLinks() {
  for (const link of document.querySelectorAll('a[href]')) {
    // href diperiksa ulang karena daftar video memakai ulang elemen <a> yang sama.
    const path = link.getAttribute('href');
    if (link.dataset.drooll === path) continue;
    link.dataset.drooll = path;
    // Tautan profil punya class sendiri, supaya mengikuti pengaturan Akses Profil tanpa dihitung ulang.
    const profile = isProfileUrl(path);
    const blocked = !FEED_LINK.test(path) && !profile && !isAllowed(path);
    const hasVideo = link.querySelector('video') !== null;
    link.classList.toggle('drooll-inert', blocked && !hasVideo);
    link.classList.toggle('drooll-profile', profile && !hasVideo);
  }
}

/** Bagikan, DM, dan audio tidak punya href; kunci tombol pembungkus ikonnya. */
function disarmExitButtons() {
  for (const icon of iconsLabeled(exitLabels)) {
    if (inDialog(icon)) continue; // Tombol "Kirim" di panel komentar tetap berfungsi.
    const button = icon.closest('button, [role="button"], a') || icon;
    if (!button.querySelector('video')) button.classList.add('drooll-inert');
  }
}

// --- Suara ----------------------------------------------------------------------------------
// Instagram selalu mulai tanpa suara. Mengetuk videonya sekali menyalakan suara untuk seluruh sesi.
const turnSoundOn = soundStarter(video => {
  fillScreen();
  const box = video.getBoundingClientRect();
  const target = document.elementFromPoint(innerWidth / 2, box.top + box.height * 0.3);
  // Yang teratas bisa panel atau tautan; hanya lapisan di dalam feed yang boleh diketuk.
  return target && feedScroller?.contains(target) && !target.closest('a, button, [aria-label]') ? target : null;
});
document.addEventListener('playing', turnSoundOn, true);

// --- Geseran --------------------------------------------------------------------------------
// Instagram menggerakkan videonya sendiri lewat transform, bukan lewat gulir browser, dan selalu berhenti pas di satu
// video. Jangan pernah menggulir penggulir feed dari sini: dua penggerak yang berebut membuat layarnya meleset.
// Yang kurang hanya kepekaannya: geseran yang jelas tetapi pelan dikembalikan ke video lama, padahal tarikan yang
// melewati separuh layar selalu pindah dengan mulus. Jadi saat jari dilepas, tarikannya diteruskan sampai ke sana.
const PAGE_SHARE = 0.15; // Bagian dari tinggi layar yang sudah berarti pindah video.
const COMMIT_SHARE = 0.53; // Sedikit di atas batas pindah milik Instagram.
const GLIDE_SHARE = 0.44; // Mulai dari sini perpindahan bisa terjadi kapan saja, juga selagi jari masih menahan.
const GLIDE_MS = 900;
const CANCEL_RATIO = 0.85; // Jari yang mundur dari titik terjauhnya sampai bagian ini berarti batal pindah.
let swipe = null;
let releaseTouch = null; // Lepasnya jari yang belum diteruskan ke Instagram.
let glideTimer = 0;

// Saat berpindah, Instagram berhenti sampai 90 ms untuk menyiapkan video berikutnya. Dengan transisi CSS gerakannya
// dijalankan GPU, jadi tetap mengalir selama jeda itu. Selama jari menggeser transisinya mati, supaya tidak tertinggal.
function setGlide(on) {
  clearTimeout(glideTimer);
  feedScroller?.toggleAttribute('data-drooll-glide', on);
  if (on) glideTimer = setTimeout(setGlide, GLIDE_MS, false);
}

function carry({ target, pointerId, clientX }, y) {
  const send = type => target.dispatchEvent(new PointerEvent(type, {
    bubbles: true, cancelable: true, composed: true, pointerId, pointerType: 'touch', isPrimary: true,
    buttons: type === 'pointerup' ? 0 : 1, clientX, clientY: y,
  }));
  const release = () => {
    if (releaseTouch !== release) return;
    releaseTouch = null;
    send('pointerup');
  };
  releaseTouch = release;
  send('pointermove');
  // Dua frame: transisinya harus sudah berjalan sebelum Instagram sibuk.
  requestAnimationFrame(() => requestAnimationFrame(release));
}

document.addEventListener('pointerdown', event => {
  releaseTouch?.();
  setGlide(false);
  const single = event.isPrimary && event.pointerType === 'touch' && feedScroller?.contains(event.target);
  swipe = single ? { id: event.pointerId, x: event.clientX, y: event.clientY, farthest: 0 } : null;
}, true);

document.addEventListener('pointermove', event => {
  if (!event.isTrusted || event.pointerId !== swipe?.id) return;
  const distance = Math.abs(event.clientY - swipe.y);
  swipe.farthest = Math.max(swipe.farthest, distance);
  if (!swipe.gliding && distance >= innerHeight * GLIDE_SHARE) {
    swipe.gliding = true;
    setGlide(true);
  }
}, true);

document.addEventListener('pointercancel', () => { swipe = null; }, true);

document.addEventListener('pointerup', event => {
  const last = swipe;
  if (!event.isTrusted || event.pointerId !== last?.id) return;
  swipe = null;
  const dx = event.clientX - last.x;
  const dy = event.clientY - last.y;
  const share = Math.abs(dy) / innerHeight;
  setGlide(true);
  if (share < PAGE_SHARE || share >= COMMIT_SHARE || Math.abs(dy) < Math.abs(dx) * 1.5) return;
  if (Math.abs(dy) < last.farthest * CANCEL_RATIO) return;
  stop(event); // Instagram baru menerima lepasnya jari setelah tarikannya sampai.
  carry(event, last.y + Math.sign(dy) * innerHeight * COMMIT_SHARE);
}, true);

// --- Tombol Back ----------------------------------------------------------------------------
// Panel komentar dan menu berada di luar penggulir feed, dan tertutup bila latar di atasnya diketuk.
const BACK_RETRY_MS = 2000;
let lastBack = 0;
function closeOverlay() {
  const top = backdrop();
  if (!top || !feedScroller?.isConnected || feedScroller.contains(top) || top.contains(feedScroller)) return false;
  // Panel yang tidak mau tertutup tidak boleh menahan pengguna; Back berikutnya kembali seperti biasa.
  const stuck = Date.now() - lastBack < BACK_RETRY_MS;
  lastBack = Date.now();
  return stuck ? false : tapBackdrop();
}

// --- Wajib login ----------------------------------------------------------------------------
// Biasanya server langsung mengalihkan tamu ke halaman login. Bila yang datang malah halaman tanpa
// video (mis. modal login di atas latar kosong), minta Android menampilkan pesan "Login diperlukan":
// navigasi ke halaman login tanpa sentuhan selalu dijawab begitu.
const LOGIN_CHECK_MS = 5000;
const hasSession = () => /(^|; )ds_user_id=/.test(document.cookie);
window.addEventListener('load', () => setTimeout(() => {
  if (!hasSession() && !document.querySelector('video')) location.href = '/accounts/login/';
}, LOGIN_CHECK_MS));

install({
  hide: [
    'a[href^="intent:"]',
    'a[href^="instagram:"]',
    'a[href*="play.google.com"]',
    'a[href*="itunes.apple.com"]',
    'input[type="search"]',
    'input[placeholder="Search"]',
    'input[placeholder="Cari"]',
    ...CALIBRATION.hide,
  ],
  inert: [
    '.drooll-inert',
    'a[href*="/reels/audio/"]',
    'a[href^="/explore/"]',
    'a[href^="/stories/"]',
    'a[href^="/direct/"]',
    'a[href^="/p/"]',
    'a[href*="threads.net"]',
    'a[href*="threads.com"]',
    ...CALIBRATION.inert,
  ],
  profile: [
    '.drooll-profile',
    // Foto profil kreator tanpa tautan
    '[role="button"]:has(> img[alt*="profile picture" i])',
    '[role="button"]:has(> img[alt*="foto profil" i])',
    '[role="button"]:has(> img[alt*="プロフィール写真"])',
    '[role="button"]:has(> img[alt*="프로필 사진"])',
  ],
  css: `
    [data-drooll-feed] { height: 100% !important; bottom: 0 !important; }
/* Instagram memasang puluhan bayangan dan blur di atas video, yang digambar ulang di setiap frame geseran: di HP
       uji hanya 13-15 fps, dan 77 fps tanpanya. Gantinya cukup digambar sekali. */
    [data-drooll-feed] *, [data-drooll-feed] *::before, [data-drooll-feed] *::after {
      filter: none !important; -webkit-backdrop-filter: none !important; backdrop-filter: none !important;
    }
    [data-drooll-feed] > [style*="transform"] { will-change: transform !important; contain: strict !important; text-shadow: 0 0 3px rgba(0, 0, 0, .6); }
    [data-drooll-glide] > [style*="transform"] { transition: transform 110ms linear !important; }
    [data-drooll-feed] svg { background: radial-gradient(closest-side, rgba(0, 0, 0, .35), transparent); }
  `,
  onBack: closeOverlay,
  onMutate() {
    turnSoundOn();
    hideNavigation();
    hideBarsByIcon();
    fillScreen();
    hideAppPrompts();
    disarmLinks();
    disarmExitButtons();
  },
});
