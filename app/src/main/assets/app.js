/* Slate App Assets */

function startApp() {
    document.body.classList.add("loaded");
    const loader = document.getElementById("loader-wrapper");
    if (loader) {
        loader.style.pointerEvents = "none";
        loader.style.display = "none";
        loader.style.visibility = "hidden";
    }
}
if (document.readyState === "complete" || document.readyState === "interactive") {
    startApp();
} else {
    document.addEventListener("DOMContentLoaded", startApp);
    window.addEventListener("load", startApp);
}
setTimeout(startApp, 200);

const HISTORY_KEY = "albox_history";
const FAV_KEY = "albox_favorites";
const PERF_KEY = "albox_perf_mode";
const SUB_SETTINGS_KEY = "albox_sub_settings";
const CUSTOM_FONT_KEY = "albox_custom_font";
const SKIP_INTRO_KEY = "skip_intro";
const SKIP_OUTRO_KEY = "skip_outro";
const SKIP_CUTS_KEY = "skip_cuts";

function loadPerfMode() {
    const isPerf = localStorage.getItem(PERF_KEY) === "true";
    if (isPerf) {
        document.body.classList.add("perf-mode");
        document.getElementById("perfToggle").checked = true;
    }
    document.getElementById("skipIntroToggle").checked = localStorage.getItem(SKIP_INTRO_KEY) === "true";
    document.getElementById("skipOutroToggle").checked = localStorage.getItem(SKIP_OUTRO_KEY) === "true";
    document.getElementById("skipCutsToggle").checked = localStorage.getItem(SKIP_CUTS_KEY) === "true";
}

function extractSeriesName(title) {
    if (!title) return "";
    let s = String(title).trim();
    if (s.includes(" - ")) {
        s = s.split(" - ")[0].trim();
    } else if (s.includes(" : ")) {
        s = s.split(" : ")[0].trim();
    }
    s = s.replace(/^S\d+E\d+\s*[-_:]\s*/i, "")
         .replace(/\s*[-_:]?\s*S\d+E\d+$/i, "")
         .replace(/\s*[-_:]?\s*(الموسم|موسم)\s*\d+.*$/i, "")
         .replace(/\s*[-_:]?\s*(الحلقة|حلقة|ep|episode)\s*\d+.*$/i, "")
         .replace(/\s*[-_:]?\s*(مسلسل|فيلم)\s*$/i, "")
         .trim();
    return s;
}

function getShowKey(item) {
    if (!item) return "";
    
    const sName = extractSeriesName(item.title || "");
    const cleanName = sName.toLowerCase().replace(/[^a-z0-9\u0600-\u06FF]/g, "");
    if (cleanName.length > 1) {
        return "show_name_" + cleanName;
    }
    
    const normShowId = String(item.showId || "").replace(/^local_/, "");
    const normEpId = String(item.epId || item.id || "").replace(/^local_/, "");
    if (normShowId && normShowId !== normEpId && !normShowId.startsWith("local_")) {
        return "show_id_" + normShowId;
    }
    
    return "ep_" + normEpId;
}

function getRawHistoryList() {
    let list = [];
    try {
        if (window.AndroidNative && window.AndroidNative.getHistoryJson) {
            const nativeStr = window.AndroidNative.getHistoryJson();
            if (nativeStr) list = JSON.parse(nativeStr);
        } else {
            list = JSON.parse(localStorage.getItem(HISTORY_KEY) || "[]");
        }
    } catch (e) {
        list = [];
    }
    return Array.isArray(list) ? list : [];
}

function getHistory() {
    const list = getRawHistoryList();
    const seen = new Set();
    const cleanHistory = [];
    for (const item of list) {
        if (!item || (!item.epId && !item.id)) continue;
        const key = getShowKey(item);
        if (!seen.has(key)) {
            seen.add(key);
            cleanHistory.push(item);
        }
    }
    return cleanHistory;
}

function saveHistory(item) {
    if (!item || (!item.epId && !item.id)) return;
    const normEpId = String(item.epId || item.id).replace(/^local_/, "");
    item.epId = normEpId;
    
    const itemKey = getShowKey(item);
    let history = getHistory();

    const existingIndex = history.findIndex(h => getShowKey(h) === itemKey);
    const existingItem = existingIndex > -1 ? history[existingIndex] : null;

    if (!item.image && existingItem && existingItem.image) {
        item.image = existingItem.image;
    }
    if (!item.image) {
        item.image = localStorage.getItem("slate_ep_poster_" + normEpId) || localStorage.getItem("slate_download_poster_" + normEpId) || "";
    }
    if (!item.image && window.downloadManager) {
        const dlItem = window.downloadManager.items.get(normEpId) || window.downloadManager.items.get(String(item.epId));
        if (dlItem && dlItem.poster) item.image = dlItem.poster;
    }
    if (!item.image && (item.showId || (existingItem && existingItem.showId))) {
        const sId = item.showId || (existingItem && existingItem.showId);
        item.image = localStorage.getItem("slate_show_poster_" + String(sId)) || "";
    }

    if (existingItem && existingItem.showId && String(existingItem.showId) !== String(existingItem.epId) && !String(existingItem.showId).startsWith("local_")) {
        if (!item.showId || item.showId === item.epId || String(item.showId).startsWith("local_")) {
            item.showId = existingItem.showId;
        }
    }

    if (item.image) {
        try {
            localStorage.setItem("slate_ep_poster_" + normEpId, item.image);
            localStorage.setItem("slate_download_poster_" + normEpId, item.image);
            if (item.showId) localStorage.setItem("slate_show_poster_" + String(item.showId), item.image);
        } catch (e) {}
    }

    history = history.filter(h => getShowKey(h) !== itemKey);
    history.unshift(item);
    if (history.length > 50) history.pop();

    const jsonStr = JSON.stringify(history);
    localStorage.setItem(HISTORY_KEY, jsonStr);
    try {
        if (window.AndroidNative && window.AndroidNative.saveHistoryJson) {
            window.AndroidNative.saveHistoryJson(jsonStr);
        }
    } catch (e) {}
}

function deleteHistoryItem(epId) {
    if (!epId) return;
    const normEpId = String(epId).replace(/^local_/, "");
    let history = getHistory();
    const target = history.find(h => {
        const normH = String(h.epId || h.id || "").replace(/^local_/, "");
        return normH === normEpId || String(h.epId) === String(epId);
    });
    const targetKey = target ? getShowKey(target) : null;

    history = history.filter(h => {
        const normH = String(h.epId || h.id || "").replace(/^local_/, "");
        const normShow = String(h.showId || "").replace(/^local_/, "");
        if (normH === normEpId || normShow === normEpId || String(h.epId) === String(epId)) return false;
        if (targetKey && getShowKey(h) === targetKey) return false;
        return true;
    });

    const jsonStr = JSON.stringify(history);
    localStorage.setItem(HISTORY_KEY, jsonStr);
    try {
        if (window.AndroidNative && window.AndroidNative.saveHistoryJson) {
            window.AndroidNative.saveHistoryJson(jsonStr);
        }
    } catch (e) {}
}

function removeHistoryCard(epId) {
    deleteHistoryItem(epId);
    const card = document.querySelector(`[data-history-epid="${epId}"]`);
    if (card) {
        card.style.transform = 'scale(0.8)';
        card.style.opacity = '0';
        card.style.transition = 'transform 0.2s ease, opacity 0.2s ease';
        setTimeout(() => {
            card.remove();
            const listGrid = document.getElementById("listGrid");
            const remaining = listGrid ? listGrid.querySelectorAll('.list-card') : [];
            if (remaining.length === 0 && listGrid) {
                listGrid.innerHTML = '<div class="empty-text">لم تشاهد أي شيء بعد.</div>';
            }
        }, 200);
    }
    showToast("تم الحذف من سجل المشاهدة");
}

function getHistoryItem(epId) {
    if (!epId) return null;
    const normEpId = String(epId).replace(/^local_/, "");
    return getRawHistoryList().find(h => {
        const normH = String(h.epId || h.id || "").replace(/^local_/, "");
        return normH === normEpId || String(h.epId) === String(epId);
    });
}

function getEpisodeProgress(epId) {
    if (!epId) return { progress: 0, currentTime: 0, duration: 0, isCompleted: false };
    const normEpId = String(epId).replace(/^local_/, "");
    
    // Check if explicitly marked completed
    const isSavedCompleted = localStorage.getItem("slate_ep_completed_" + normEpId) === "true";

    // 1. Direct localStorage progress (most recent / real-time)
    const savedSec = parseFloat(localStorage.getItem("slate_ep_progress_" + normEpId) || "0");
    const savedDur = parseFloat(localStorage.getItem("slate_ep_duration_" + normEpId) || "0");

    // 2. Raw history list
    const watched = getHistoryItem(epId);

    let currentTime = 0;
    let duration = 0;
    let progress = 0;

    if (savedSec > 0 && savedDur > 0) {
        currentTime = savedSec;
        duration = savedDur;
        progress = (savedSec / savedDur) * 100;
    } else if (savedSec > 0 && watched && watched.duration > 0) {
        currentTime = savedSec;
        duration = watched.duration;
        progress = (savedSec / watched.duration) * 100;
    } else if (watched && watched.duration > 0 && watched.currentTime > 0) {
        currentTime = watched.currentTime;
        duration = watched.duration;
        progress = (watched.currentTime / watched.duration) * 100;
    } else if (watched && watched.progress > 0) {
        progress = watched.progress;
        if (watched.currentTime) currentTime = watched.currentTime;
        if (watched.duration) duration = watched.duration;
    } else if (savedSec > 0) {
        currentTime = savedSec;
        progress = 5;
    }

    if (isSavedCompleted) {
        progress = 100;
    }

    progress = Math.max(0, Math.min(100, Math.round(progress)));
    const isCompleted = isSavedCompleted || progress >= 90;

    return { progress, currentTime, duration, isCompleted };
}

function updateEpisodesListProgress() {
    if (!episodesList) return;
    const cards = episodesList.querySelectorAll(".episode-card");
    if (!cards || cards.length === 0) return;
    const checkSvg = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="3" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>';

    cards.forEach(card => {
        const epId = card.dataset.epId;
        if (!epId) return;
        const { progress, isCompleted } = getEpisodeProgress(epId);

        const progressFill = card.querySelector(".ep-progress-fill");
        if (progressFill) {
            progressFill.style.width = progress + "%";
        }
        const progressBar = card.querySelector(".ep-progress");
        if (progressBar) {
            progressBar.style.display = progress > 0 ? "block" : "none";
        }

        let watchedEl = card.querySelector(".ep-watched");
        if (isCompleted) {
            card.classList.add("completed-episode");
            if (!watchedEl) {
                const thumb = card.querySelector(".ep-thumb");
                if (thumb) {
                    const badge = document.createElement("div");
                    badge.className = "ep-watched";
                    badge.title = "تمت المشاهدة";
                    badge.innerHTML = checkSvg;
                    badge.addEventListener("click", (e) => {
                        e.stopPropagation();
                        toggleEpisodeWatched(epId);
                    });
                    thumb.appendChild(badge);
                }
            }
        } else {
            card.classList.remove("completed-episode");
            if (watchedEl) {
                watchedEl.remove();
            }
        }

        const dlBtn = card.querySelector(".ep-download-btn");
        if (dlBtn) {
            const existingDl = (typeof downloadManager !== "undefined" && downloadManager.items) ? downloadManager.items.get(String(epId)) : null;
            if (existingDl && existingDl.status === "completed") {
                dlBtn.className = "ep-download-btn completed ios-glow";
                dlBtn.innerHTML = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2.5" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>';
            }
        }
    });
}

function toggleEpisodeWatched(epId) {
    if (!epId) return;
    const normEpId = String(epId).replace(/^local_/, "");
    const isCompleted = localStorage.getItem("slate_ep_completed_" + normEpId) === "true";
    if (isCompleted) {
        try {
            localStorage.removeItem("slate_ep_completed_" + normEpId);
            localStorage.removeItem("slate_ep_progress_" + normEpId);
        } catch(e) {}
        showToast("تم إلغاء تحديد المشاهدة");
    } else {
        try {
            localStorage.setItem("slate_ep_completed_" + normEpId, "true");
        } catch(e) {}
        showToast("تم تحديد الحلقة كمشاهدة");
    }
    updateEpisodesListProgress();
}

function getHistoryShow(showId) {
    if (!showId) return null;
    const normShowId = String(showId).replace(/^local_/, "");
    return getHistory().find(h => {
        const normShow = String(h.showId || "").replace(/^local_/, "");
        if (normShow === normShowId || String(h.showId) === String(showId)) return true;
        if (typeof currentItem !== "undefined" && currentItem && currentItem.title) {
            const currentShowKey = getShowKey({ title: currentItem.title, showId: showId });
            if (getShowKey(h) === currentShowKey) return true;
        }
        return false;
    });
}

function getFavorites() {
    try {
        if (window.AndroidNative && window.AndroidNative.getFavoritesJson) {
            const nativeStr = window.AndroidNative.getFavoritesJson();
            if (nativeStr) return JSON.parse(nativeStr);
        }
    } catch (e) {}
    return JSON.parse(localStorage.getItem(FAV_KEY) || "[]");
}

function toggleFavorite(item) {
    let favs = getFavorites();
    const index = favs.findIndex(f => f.id === item.id);
    if (index > -1) favs.splice(index, 1);
    else favs.unshift({ id: item.id, title: item.title, image: item.style.image });
    const jsonStr = JSON.stringify(favs);
    localStorage.setItem(FAV_KEY, jsonStr);
    try {
        if (window.AndroidNative && window.AndroidNative.saveFavoritesJson) {
            window.AndroidNative.saveFavoritesJson(jsonStr);
        }
    } catch (e) {}
    updateFavButton(item.id);
}

function isFavorite(id) { return getFavorites().some(f => f.id === id); }

function updateFavButton(id) {
    const btn = document.getElementById("favButton");
    if (isFavorite(id)) btn.classList.add("active");
    else btn.classList.remove("active");
}

function formatNumbers(num) {
    const n = parseInt(num || 0);
    if (isNaN(n)) return "0";
    if (n >= 1000000) return (n / 1000000).toFixed(1).replace(/\.0$/, "") + "M";
    if (n >= 1000) return (n / 1000).toFixed(1).replace(/\.0$/, "") + "K";
    return n.toLocaleString("en-US");
}

const root = document.documentElement;
const subOverlay = document.getElementById("subOverlay");
const subTextEl = document.getElementById("subText");

function saveSubSettings() {
    const settings = {
        size: root.style.getPropertyValue("--sub-size").trim() || "20px",
        bg: root.style.getPropertyValue("--sub-bg").trim() || "rgba(0,0,0,0.6)",
        color: root.style.getPropertyValue("--sub-color").trim() || "#ffffff",
        font: root.style.getPropertyValue("--sub-font").trim() || "'Readex Pro', sans-serif",
        stroke: root.style.getPropertyValue("--sub-stroke").trim() || "none",
        pos: subOverlay.style.bottom.replace("px", "") || "80"
    };
    localStorage.setItem(SUB_SETTINGS_KEY, JSON.stringify(settings));
}

function loadSubSettings() {
    const saved = JSON.parse(localStorage.getItem(SUB_SETTINGS_KEY) || "{}");
    if (Object.keys(saved).length === 0) return;

    root.style.setProperty("--sub-size", saved.size);
    document.getElementById("sizeSlider").value = parseInt(saved.size);
    document.getElementById("sizeValue").innerText = saved.size;

    root.style.setProperty("--sub-bg", saved.bg);
    document.querySelectorAll("#bgOptions .opt-btn").forEach(b => {
        b.classList.toggle("active", b.dataset.bg === saved.bg);
    });

    root.style.setProperty("--sub-color", saved.color);
    document.querySelectorAll("#colorOptions .opt-color").forEach(b => {
        b.classList.toggle("active", b.dataset.color === saved.color);
    });

    root.style.setProperty("--sub-font", saved.font);
    const fontSelect = document.getElementById("fontSelect");
    let optionExists = Array.from(fontSelect.options).some(opt => opt.value === saved.font);
    if (!optionExists && saved.font === "'CustomUploadedFont', sans-serif") {
        loadCustomFont();
    }
    fontSelect.value = saved.font;

    root.style.setProperty("--sub-stroke", saved.stroke);
    document.getElementById("strokeToggle").checked = (saved.stroke !== "none");

    subOverlay.style.bottom = saved.pos + "px";
    document.getElementById("posSlider").value = parseInt(saved.pos);
}

function applyCustomFont(fontUrl, fontName) {
    let styleTag = document.getElementById("custom-font-style");
    if (!styleTag) {
        styleTag = document.createElement("style");
        styleTag.id = "custom-font-style";
        document.head.appendChild(styleTag);
    }
    styleTag.innerHTML = "@font-face { font-family: 'CustomUploadedFont'; src: url(" + fontUrl + "); }";

    const fontSelect = document.getElementById("fontSelect");
    let customOpt = Array.from(fontSelect.options).find(opt => opt.value === "'CustomUploadedFont', sans-serif");
    if (!customOpt) {
        customOpt = document.createElement("option");
        customOpt.value = "'CustomUploadedFont', sans-serif";
        fontSelect.appendChild(customOpt);
    }
    customOpt.text = fontName || "خط مخصص";
}

function loadCustomFont() {
    const fontUrl = localStorage.getItem(CUSTOM_FONT_KEY + "_url");
    const fontName = localStorage.getItem(CUSTOM_FONT_KEY + "_name");
    if (fontUrl) {
        applyCustomFont(fontUrl, fontName);
    }
}

document.getElementById("fontUpload").addEventListener("change", function(e) {
    const file = e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = function(evt) {
        const fontUrl = evt.target.result;
        try {
            localStorage.setItem(CUSTOM_FONT_KEY + "_url", fontUrl);
            localStorage.setItem(CUSTOM_FONT_KEY + "_name", file.name);
            applyCustomFont(fontUrl, file.name);

            document.getElementById("fontSelect").value = "'CustomUploadedFont', sans-serif";
            root.style.setProperty("--sub-font", "'CustomUploadedFont', sans-serif");
            saveSubSettings();
            alert("تم رفع الخط بنجاح!");
        } catch (err) {
            alert("حجم الخط كبير جداً للمتصفح. يرجى اختيار خط أصغر.");
        }
    };
    reader.readAsDataURL(file);
});

const listScreen = document.getElementById("list-screen");
const listTitle = document.getElementById("listTitle");
const listGrid = document.getElementById("listGrid");
const listLoader = document.getElementById("listLoader");

async function openListScreen(type) {
    const listScroll = document.getElementById("listScrollContainer");
    if (listScroll) listScroll.scrollTop = 0;
    listGrid.innerHTML = "";
    listGrid.style.opacity = "0";
    listLoader.classList.remove("hidden");
    document.body.classList.add("list-open");
    
    await new Promise(r => setTimeout(r, 50));

    const checkSvg = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="3" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>';

    if (type === "fav") {
        listTitle.textContent = "المفضلة";
        const favs = getFavorites();
        if (favs.length === 0) {
            listLoader.classList.add("hidden");
            listGrid.style.opacity = "1";
            listGrid.innerHTML = '<div class="empty-text">لا يوجد محتوى في المفضلة بعد.</div>';
            return;
        }
        favs.forEach(f => {
            const card = document.createElement("div");
            card.className = "list-card ios-glow";
            card.innerHTML = '<div class="list-card-poster-wrap ios-glow"><img src="' + f.image + '" loading="lazy" decoding="async" onerror="this.src=\'https://via.placeholder.com/140x210\'"></div><div class="list-card-title">' + f.title + '</div>';
            card.addEventListener("click", () => openDetails(f.id, f.title, f.image));
            listGrid.appendChild(card);
        });
    } else {
        listTitle.textContent = "سجل المشاهدة";
        const history = getHistory();
        if (history.length === 0) {
            listLoader.classList.add("hidden");
            listGrid.style.opacity = "1";
            listGrid.innerHTML = '<div class="empty-text">لم تشاهد أي شيء بعد.</div>';
            return;
        }

        const posterMapByShowId = new Map();
        const posterMapBySeriesName = new Map();

        history.forEach(item => {
            const p = item.image;
            if (p && typeof p === "string" && p.trim().length > 0) {
                if (item.showId) posterMapByShowId.set(String(item.showId), p);
                const sName = extractSeriesName(item.title);
                if (sName) posterMapBySeriesName.set(sName.toLowerCase(), p);
            }
        });

        if (window.downloadManager && window.downloadManager.items) {
            window.downloadManager.items.forEach(dl => {
                const p = dl.poster;
                if (p && typeof p === "string" && p.trim().length > 0) {
                    const normEp = String(dl.id).replace(/^local_/, "");
                    localStorage.setItem("slate_download_poster_" + normEp, p);
                    localStorage.setItem("slate_ep_poster_" + normEp, p);
                    const sName = downloadManager.getSeriesName ? downloadManager.getSeriesName(dl) : extractSeriesName(dl.title);
                    if (sName) posterMapBySeriesName.set(sName.toLowerCase(), p);
                }
            });
        }

        history.forEach(h => {
            const normEpId = String(h.epId || h.id || "").replace(/^local_/, "");
            const isMovie = h.type === "MOVIE";
            const progress = (h.currentTime && h.duration > 0) ? Math.min(100, Math.round((h.currentTime / h.duration) * 100)) : 0;
            const isCompleted = progress > 90;

            let posterSrc = h.image || "";
            if (!posterSrc) {
                posterSrc = localStorage.getItem("slate_ep_poster_" + normEpId) || localStorage.getItem("slate_download_poster_" + normEpId) || "";
            }
            if (!posterSrc && window.downloadManager) {
                const dlItem = window.downloadManager.items.get(normEpId) || window.downloadManager.items.get(String(h.epId));
                if (dlItem && dlItem.poster) posterSrc = dlItem.poster;
            }
            if (!posterSrc && h.showId) {
                posterSrc = posterMapByShowId.get(String(h.showId)) || localStorage.getItem("slate_show_poster_" + String(h.showId)) || "";
            }
            if (!posterSrc) {
                const sName = extractSeriesName(h.title);
                if (sName) posterSrc = posterMapBySeriesName.get(sName.toLowerCase()) || "";
            }

            if (posterSrc) {
                h.image = posterSrc;
                try {
                    localStorage.setItem("slate_ep_poster_" + normEpId, posterSrc);
                    if (h.showId) localStorage.setItem("slate_show_poster_" + String(h.showId), posterSrc);
                } catch (e) {}
            }

            const card = document.createElement("div");
            card.className = "list-card history-card ios-glow";
            card.setAttribute("data-history-epid", normEpId);

            let innerHtml = `
                <div class="list-card-poster-wrap">
                    ${posterSrc ? `<img src="${posterSrc}" alt="${h.title || ''}" loading="lazy" decoding="async" onerror="this.style.display='none'; if (this.nextElementSibling) this.nextElementSibling.style.display='flex';">` : ''}
                    <div class="list-card-placeholder" style="${posterSrc ? 'display:none;' : ''}">
                        <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="1.8" stroke="currentColor">
                            <path stroke-linecap="round" stroke-linejoin="round" d="M21 12a9 9 0 11-18 0 9 9 0 0118 0z" />
                            <path stroke-linecap="round" stroke-linejoin="round" d="M15.91 11.672a.375.375 0 010 .656l-5.603 3.113a.375.375 0 01-.557-.328V8.887c0-.286.307-.466.557-.327l5.603 3.112z" />
                        </svg>
                    </div>
                    <button class="history-delete-btn" title="حذف من السجل" onclick="event.stopPropagation(); removeHistoryCard('${normEpId}')">
                        <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2.5" stroke="currentColor">
                            <path stroke-linecap="round" stroke-linejoin="round" d="M6 18L18 6M6 6l12 12" />
                        </svg>
                    </button>
                    ${isCompleted ? '<div class="list-card-watched">' + checkSvg + '</div>' : ''}
                    ${!isCompleted && progress > 0 ? `<div class="list-card-progress"><div class="list-card-progress-fill" style="width:${progress}%"></div></div>` : ''}
                </div>
                <div class="list-card-title">${extractSeriesName(h.title) || h.title || 'فيديو'}</div>
            `;
            card.innerHTML = innerHtml;
            card.addEventListener("click", () => {
                if (window.downloadManager && (window.downloadManager.items.has(normEpId) || window.downloadManager.items.has(String(h.epId)))) {
                    openPlayer(h.title, normEpId, posterSrc);
                } else if (h.showId && String(h.showId) !== normEpId) {
                    openDetails(h.showId, h.title, posterSrc);
                } else {
                    openPlayer(h.title, normEpId, posterSrc);
                }
            });
            listGrid.appendChild(card);
        });
    }

    const imgPromises = [];
    listGrid.querySelectorAll("img").forEach(img => {
        if (!img.complete) {
            imgPromises.push(new Promise(resolve => {
                img.onload = resolve;
                img.onerror = resolve;
            }));
        }
    });

    await Promise.all(imgPromises);
    listLoader.classList.add("hidden");
    listGrid.style.opacity = "1";
}

document.getElementById("favBtn").addEventListener("click", () => openListScreen("fav"));
document.getElementById("historyBtn").addEventListener("click", () => openListScreen("history"));
document.getElementById("listBackBtn").addEventListener("click", () => document.body.classList.remove("list-open"));

function formatDuration(sec) {
    if (!sec || isNaN(sec)) return "";
    const mins = Math.round(sec / 60);
    const hrs = Math.floor(mins / 60);
    const remMins = mins % 60;
    if (hrs > 0) return hrs + "س " + remMins + "د";
    return mins + "د";
}

const searchInput = document.getElementById("searchInput");
const searchResults = document.getElementById("searchResults");
const scrollInner = document.getElementById("scrollInner");
const searchScrollContainer = document.getElementById("searchScrollContainer");
const searchContainer = document.querySelector(".search-container");
let debounceTimer;

// Handle Keyboard Lift & Viewport Adaptation
let isSearchInputFocused = false;
let normalBaseWindowHeight = window.innerHeight || 800;
window._androidImeHeight = 0;

function updateBaseWindowHeight() {
    if (!isSearchInputFocused && !document.body.classList.contains("keyboard-open")) {
        normalBaseWindowHeight = Math.max(normalBaseWindowHeight, window.innerHeight || 0);
    }
}
window.addEventListener("resize", updateBaseWindowHeight);

function calculateLiftAmount() {
    // 1. If native Android IME insets were passed
    if (window._androidImeHeight && window._androidImeHeight > 80) {
        return Math.min(195, Math.max(130, Math.round(window._androidImeHeight * 0.52)));
    }

    // 2. If window resized (adjustResize)
    const currentH = window.innerHeight;
    const diff = Math.max(0, normalBaseWindowHeight - currentH);
    if (diff > 80) {
        return Math.min(195, Math.max(130, Math.round(diff * 0.52)));
    }

    // 3. If visualViewport resized
    if (window.visualViewport) {
        const vvDiff = Math.max(0, normalBaseWindowHeight - window.visualViewport.height);
        if (vvDiff > 80) {
            return Math.min(195, Math.max(130, Math.round(vvDiff * 0.52)));
        }
    }

    // 4. Default guaranteed upward lift whenever keyboard is active or search is focused
    const baseH = normalBaseWindowHeight || window.innerHeight || 800;
    return Math.min(180, Math.max(140, Math.round(baseH * 0.20)));
}

function updateResultsOverflow() {
    if (!searchResults) return;
    if (!searchResults.classList.contains("active")) {
        searchResults.classList.remove("has-overflow");
        return;
    }
    const currentScroll = searchResults.scrollTop;
    const clientH = searchResults.clientHeight;
    const scrollH = searchResults.scrollHeight;
    
    // There is overflow if scrollH exceeds clientH by more than 4px
    const hasMore = scrollH > (clientH + 4);
    // If the user has scrolled to the bottom (within 8px), fade out can be disabled
    const atBottom = (currentScroll + clientH) >= (scrollH - 8);

    if (hasMore && !atBottom) {
        searchResults.classList.add("has-overflow");
    } else {
        searchResults.classList.remove("has-overflow");
    }
}

let keyboardRafId = null;
function scheduleKeyboardUpdate() {
    if (keyboardRafId) cancelAnimationFrame(keyboardRafId);
    keyboardRafId = requestAnimationFrame(() => {
        keyboardRafId = null;
        updateKeyboardPosition();
    });
}

function updateKeyboardPosition() {
    if (!searchScrollContainer) return;

    const hasResults = searchResults && searchResults.classList.contains("active");

    if (!isSearchInputFocused) {
        document.body.classList.remove("keyboard-open");
        if (searchContainer) searchContainer.classList.remove("keyboard-focused");

        if (hasResults) {
            document.body.classList.add("has-search-results");
            const isLandscape = (window.innerHeight < 520);
            const lift = isLandscape ? 60 : 95;
            searchScrollContainer.style.setProperty("--search-lift", `-${lift}px`);

            // Results return to natural height (42vh / guaranteed margin before bottom edge)
            const visibleH = window.innerHeight || 800;
            const targetContainerBottom = isLandscape ? 90 : Math.round((visibleH * 0.42) - lift + 30);
            const maxSafeHeight = Math.max(120, Math.floor(visibleH - targetContainerBottom - 30));
            const naturalHeight = Math.min(Math.round(visibleH * 0.42), maxSafeHeight);

            searchResults.style.setProperty("--search-results-max-height", `${naturalHeight}px`);
            searchResults.style.maxHeight = `${naturalHeight}px`;
        } else {
            document.body.classList.remove("has-search-results");
            searchScrollContainer.style.setProperty("--search-lift", "0px");
            if (searchResults) {
                searchResults.style.removeProperty("--search-results-max-height");
                searchResults.style.maxHeight = "";
            }
        }
        setTimeout(updateResultsOverflow, 50);
        return;
    }

    // Keyboard is open / search focused: Apply upward lift
    document.body.classList.add("keyboard-open");
    if (searchContainer) searchContainer.classList.add("keyboard-focused");

    const liftAmount = calculateLiftAmount();
    searchScrollContainer.style.setProperty("--search-lift", `-${liftAmount}px`);

    // Dynamically calculate searchResults max height to leave at least 24px before keyboard
    if (searchResults && searchContainer) {
        const isLandscape = (window.innerHeight < 520);
        const visibleH = window.visualViewport ? window.visualViewport.height : (window.innerHeight - (window._androidImeHeight || 0));
        const targetContainerBottom = isLandscape ? 85 : Math.max(90, Math.round((window.innerHeight * 0.42) - liftAmount + 30));
        const availableBelow = Math.max(100, Math.floor(visibleH - targetContainerBottom - 24));
        searchResults.style.setProperty("--search-results-max-height", `${availableBelow}px`);
        if (hasResults) {
            searchResults.style.maxHeight = `${availableBelow}px`;
        }
    }
    setTimeout(updateResultsOverflow, 50);
}

// Native Android IME bridge callback
window.onAndroidImeInsets = function(imeDp, isImeVisible) {
    window._androidImeHeight = imeDp || 0;
    isSearchInputFocused = isImeVisible;
    scheduleKeyboardUpdate();
};

if (window.visualViewport) {
    window.visualViewport.addEventListener("resize", scheduleKeyboardUpdate);
    window.visualViewport.addEventListener("scroll", scheduleKeyboardUpdate);
}

window.addEventListener("resize", scheduleKeyboardUpdate);

if (searchResults) {
    searchResults.addEventListener("scroll", () => {
        updateResultsOverflow();
    }, { passive: true });
}

searchInput.addEventListener("focus", function() {
    isSearchInputFocused = true;
    scheduleKeyboardUpdate();
});

searchInput.addEventListener("blur", function() {
    setTimeout(() => {
        if (document.activeElement !== searchInput) {
            isSearchInputFocused = false;
            scheduleKeyboardUpdate();
        }
    }, 120);
});

// Strict Scroll Prevention: Lock body and search-screen touchmove except inside active search results or scrollable containers
document.addEventListener("touchmove", function(e) {
    if (e.target.closest("#searchResults, .screen-scroll-container, .settings-inner, .suggestions-list, .seasons-tabs")) {
        return;
    }
    if (e.cancelable) {
        const searchScreen = document.querySelector(".search-screen");
        if ((searchScreen && searchScreen.contains(e.target)) || e.target === document.body || e.target === document.documentElement) {
            e.preventDefault();
        }
    }
}, { passive: false });

searchInput.addEventListener("input", function(e) {
    clearTimeout(debounceTimer);
    const query = e.target.value.trim();
    if (query.length === 0) {
        searchResults.classList.remove("active");
        searchResults.classList.remove("has-overflow");
        document.body.classList.remove("has-search-results");
        scrollInner.innerHTML = "";
        updateKeyboardPosition();
        return;
    }
    debounceTimer = setTimeout(async () => {
        try {
            const res = await fetch("/search?term=" + encodeURIComponent(query));
            const data = await res.json();
            displayResults(data.results || []);
        } catch (err) {
            scrollInner.innerHTML = '<div style="text-align: center; color: #FF3B30; padding: 20px;">فشل الاتصال بالخادم</div>';
            searchResults.classList.add("active");
            document.body.classList.add("has-search-results");
            updateKeyboardPosition();
            setTimeout(updateResultsOverflow, 50);
        }
    }, 300);
});

function displayResults(results) {
    scrollInner.innerHTML = "";
    if (results.length === 0) {
        scrollInner.innerHTML = '<div style="text-align: center; color: #8E8E93; padding: 20px;">لا توجد نتائج مطابقة</div>';
        searchResults.classList.add("active");
        document.body.classList.add("has-search-results");
        updateKeyboardPosition();
        setTimeout(updateResultsOverflow, 50);
        return;
    }
    results.forEach(item => {
        const resultItem = document.createElement("div");
        resultItem.classList.add("result-item");
        resultItem.innerHTML = '<img src="' + item.style.image + '" class="result-poster" loading="lazy" decoding="async" onerror="this.src=\'https://via.placeholder.com/45x68\'"><div class="result-info"><div class="result-title">' + item.title + '</div><div class="result-meta">' + (item.year || "") + ' • ' + (item.type === "SERIES" ? "مسلسل" : "فيلم") + '</div></div>';
        resultItem.addEventListener("click", () => openDetails(item.id, item.title, item.style.image));
        scrollInner.appendChild(resultItem);
    });
    searchResults.classList.add("active");
    document.body.classList.add("has-search-results");
    updateKeyboardPosition();
    setTimeout(updateResultsOverflow, 50);
    setTimeout(updateResultsOverflow, 180);
}

const detailsContent = document.getElementById("detailsContent");
const detailsLoader = document.getElementById("detailsLoader");
const episodesMemoryCache = new Map();
const episodesFetchPromises = new Map();

function fetchSeasonEpisodes(showId, seasonId) {
    const key = String(showId) + "_" + (seasonId ? String(seasonId) : "all");
    if (episodesMemoryCache.has(key)) {
        return Promise.resolve(episodesMemoryCache.get(key));
    }
    if (episodesFetchPromises.has(key)) {
        return episodesFetchPromises.get(key);
    }
    const url = seasonId ? ("/details?id=" + showId + "&season_id=" + seasonId) : ("/details?id=" + showId);
    const p = fetch(url)
        .then(r => r.json())
        .then(data => {
            let episodes = [];
            (data.sections || []).forEach(sec => {
                (sec.data || []).forEach(item => {
                    if (item.type === "episode") episodes.push(item);
                });
            });
            episodesMemoryCache.set(key, episodes);
            episodesFetchPromises.delete(key);
            return episodes;
        })
        .catch(err => {
            episodesFetchPromises.delete(key);
            throw err;
        });
    episodesFetchPromises.set(key, p);
    return p;
}

const episodesFilesCache = new Map();
const episodesFilesPromises = new Map();

function fetchEpisodeFiles(epId) {
    if (!epId) return Promise.resolve(null);
    const key = String(epId).replace(/^local_/, "");
    if (episodesFilesCache.has(key)) {
        return Promise.resolve(episodesFilesCache.get(key));
    }
    if (episodesFilesPromises.has(key)) {
        return episodesFilesPromises.get(key);
    }
    const p = fetch("/files?ep_id=" + encodeURIComponent(key))
        .then(r => r.json())
        .then(data => {
            if (data && data.videos && data.videos.length > 0) {
                episodesFilesCache.set(key, data);
            }
            episodesFilesPromises.delete(key);
            return data;
        })
        .catch(err => {
            episodesFilesPromises.delete(key);
            return null;
        });
    episodesFilesPromises.set(key, p);
    return p;
}

async function openDetails(id, fallbackTitle, fallbackImg) {
    if (searchInput) searchInput.blur();
    isSearchInputFocused = false;
    currentItem = { id: id, title: fallbackTitle, style: { image: fallbackImg } };
    document.body.classList.remove("list-open");
    document.body.classList.add("details-open");
    const detScroll = document.getElementById("detailsScrollContainer");
    if (detScroll) detScroll.scrollTop = 0;
    detailsContent.classList.remove("visible");
    detailsLoader.classList.remove("hidden");

    document.getElementById("detailsBackdrop").src = "";
    document.getElementById("detailsPoster").src = "";

    try {
        const res = await fetch("/details?id=" + id);
        const data = await res.json();
        const info = data.post_info || {};

        const backdropUrl = info.background_image || info.image || fallbackImg;
        const posterUrl = info.image || fallbackImg;

        const imgPromises = [
            new Promise((resolve) => { 
                const img = new Image(); 
                img.onload = resolve; 
                img.onerror = resolve; 
                img.src = backdropUrl; 
            }),
            new Promise((resolve) => { 
                const img = new Image(); 
                img.onload = resolve; 
                img.onerror = resolve; 
                img.src = posterUrl; 
            })
        ];

        await Promise.all(imgPromises);

        document.getElementById("detailsBackdrop").src = backdropUrl;
        document.getElementById("detailsPoster").src = posterUrl;
        if (posterUrl) {
            try {
                localStorage.setItem("slate_show_poster_" + String(id), posterUrl);
            } catch (e) {}
        }
        if (currentItem && currentItem.style) {
            currentItem.style.image = posterUrl;
        }
        document.getElementById("detailsTitle").textContent = info.title || fallbackTitle;
        document.getElementById("detailsYear").textContent = new Date(parseInt(info.release_date)).getFullYear() || "";
        document.getElementById("detailsType").textContent = info.type === "SERIES" ? "مسلسل" : "فيلم";
        
        const durationBadge = document.getElementById("detailsDuration");
        if (info.type === "SERIES") {
            durationBadge.style.display = "none";
        } else {
            durationBadge.style.display = "inline-flex";
            durationBadge.textContent = formatDuration(info.length);
        }

        document.getElementById("detailsRating").textContent = info.rating?.value || "9.1";
        document.getElementById("detailsPlot").textContent = info.description || "لا يوجد وصف متاح حالياً.";
        document.getElementById("detailsViews").textContent = formatNumbers(info.views);
        document.getElementById("detailsLikes").textContent = formatNumbers(info.likes);

        const suggestionsList = document.getElementById("suggestionsList");
        suggestionsList.innerHTML = "";
        let suggestions = [];
        (data.sections || []).forEach(sec => {
            if (sec.title === "مقترحات" || sec.section_type === "normalPoster") suggestions = sec.data || [];
        });
        suggestions.slice(0, 10).forEach(sugg => {
            const card = document.createElement("div");
            card.classList.add("suggestion-card", "ios-glow");
            card.innerHTML = '<div class="suggestion-poster-wrap ios-glow"><img src="' + sugg.style?.image + '" class="suggestion-poster" loading="lazy" decoding="async" onerror="this.src=\'https://via.placeholder.com/120x180\'"></div><div class="suggestion-title">' + sugg.title + '</div><div class="suggestion-year"></div>';
            card.addEventListener("click", () => openDetails(sugg.id, sugg.title, sugg.style?.image));
            suggestionsList.appendChild(card);
        });

        currentItem.type = info.type;
        currentItem.episode_id = info.episode_id || info.id || id;
        currentItem.seasons = [];
        currentItem.episodes = [];

        (data.sections || []).forEach(sec => {
            (sec.data || []).forEach(item => {
                if (item.type === "season") {
                    if (!currentItem.seasons.some(s => s.id === item.id || s.title === item.title)) {
                        currentItem.seasons.push(item);
                    }
                }
                if (item.type === "episode") currentItem.episodes.push(item);
            });
        });

        if ((!currentItem.episode_id || currentItem.episode_id === id) && currentItem.episodes.length > 0) {
            currentItem.episode_id = currentItem.episodes[0].id;
        }

        if (currentItem.seasons && currentItem.seasons.length > 0 && currentItem.episodes && currentItem.episodes.length > 0) {
            episodesMemoryCache.set(String(id) + "_" + String(currentItem.seasons[0].id), currentItem.episodes);
        }

        const watchedShow = getHistoryShow(id);
        const activeSeasonId = (watchedShow && watchedShow.seasonId) ? watchedShow.seasonId : (currentItem.seasons && currentItem.seasons.length > 0 ? currentItem.seasons[0].id : null);
        if (currentItem.seasons && currentItem.seasons.length > 0 && activeSeasonId) {
            fetchSeasonEpisodes(id, activeSeasonId).catch(() => {});
        }

        updateFavButton(id);

    } catch (err) {
        console.error(err);
    } finally {
        detailsLoader.classList.add("hidden");
        detailsContent.classList.add("visible");
    }
}

document.getElementById("favButton").addEventListener("click", () => {
    if (currentItem) toggleFavorite(currentItem);
});

document.getElementById("backButton").addEventListener("click", () => document.body.classList.remove("details-open", "eps-open"));

const epAnimeTitle = document.getElementById("epAnimeTitle");
const seasonsTabs = document.getElementById("seasonsTabs");
const episodesList = document.getElementById("episodesList");
const playButton = document.getElementById("playButton");

let currentPlayingSeasonId = null;
let currentPlayingSeasonTitle = null;

playButton.addEventListener("click", () => {
    if (!currentItem) return;

    if (currentItem.type === "MOVIE" || (currentItem.type !== "SERIES" && (!currentItem.seasons || currentItem.seasons.length === 0) && (!currentItem.episodes || currentItem.episodes.length === 0))) {
        const movieEpId = currentItem.episode_id || (currentItem.episodes && currentItem.episodes.length > 0 ? currentItem.episodes[0].id : currentItem.id);
        const moviePoster = (currentItem.style && currentItem.style.image) ? currentItem.style.image : (currentItem.image || "");
        openPlayer(currentItem.title, movieEpId, moviePoster);
    } else if (currentItem.seasons && currentItem.seasons.length > 0) {
        document.body.classList.add("eps-open");
        epAnimeTitle.textContent = currentItem.title;
        seasonsTabs.innerHTML = "";
        
        const watchedShow = getHistoryShow(currentItem.id);
        let activeSeasonId = currentItem.seasons[0].id;
        let activeSeasonIndex = 0;

        if (watchedShow && watchedShow.seasonId) {
            const foundIndex = currentItem.seasons.findIndex(s => s.id === watchedShow.seasonId);
            if (foundIndex !== -1) {
                activeSeasonIndex = foundIndex;
                activeSeasonId = watchedShow.seasonId;
            }
        }

        const tabsFrag = document.createDocumentFragment();
        currentItem.seasons.forEach((season, index) => {
            const tab = document.createElement("div");
            tab.classList.add("season-tab");
            if (index === activeSeasonIndex) tab.classList.add("active");
            tab.textContent = season.title;
            tab.addEventListener("click", () => {
                document.querySelectorAll(".season-tab").forEach(t => t.classList.remove("active"));
                tab.classList.add("active");
                currentPlayingSeasonId = season.id;
                currentPlayingSeasonTitle = season.title;
                loadEpisodes(currentItem.id, season.id, watchedShow && watchedShow.seasonId === season.id ? watchedShow.epId : null);
            });
            tabsFrag.appendChild(tab);
        });
        seasonsTabs.appendChild(tabsFrag);

        currentPlayingSeasonId = activeSeasonId;
        currentPlayingSeasonTitle = currentItem.seasons[activeSeasonIndex].title;

        const watchedEpId = (watchedShow && watchedShow.seasonId === activeSeasonId) ? watchedShow.epId : null;
        
        requestAnimationFrame(() => {
            setTimeout(() => {
                loadEpisodes(currentItem.id, activeSeasonId, watchedEpId);
            }, 25);
        });
    } else if (currentItem.episodes && currentItem.episodes.length > 0) {
        document.body.classList.add("eps-open");
        epAnimeTitle.textContent = currentItem.title;
        seasonsTabs.innerHTML = "";
        requestAnimationFrame(() => {
            setTimeout(() => {
                renderEpisodes(currentItem.episodes);
            }, 25);
        });
    } else if (currentItem.episode_id) {
        openPlayer(currentItem.title, currentItem.episode_id);
    } else {
        alert("لا توجد حلقات أو روابط مشاهدة متاحة لهذا المحتوى.");
    }
});

function cleanEpisodeTitle(title) {
    if (!title) return "";
    let str = String(title).trim();
    
    str = str.replace(/الحلقة\s+episode\s*-\s*(\d+)\s+الحلقة\s+episode\s+\1/gi, "الحلقة $1");
    str = str.replace(/الحلقة\s+episode\s*-\s*(\d+)\s+الحلقة\s+episode\s*-\s*\1/gi, "الحلقة $1");
    str = str.replace(/الحلقة\s+(\d+)\s+الحلقة\s+\1/gi, "الحلقة $1");
    str = str.replace(/episode\s+(\d+)\s+episode\s+\1/gi, "الحلقة $1");
    str = str.replace(/الحلقة\s+الحلقة/g, "الحلقة");
    str = str.replace(/الحلقة\s+episode/gi, "الحلقة");
    str = str.replace(/episode\s*-\s*(\d+)/gi, "الحلقة $1");
    str = str.replace(/episode\s*(\d+)/gi, "الحلقة $1");
    str = str.replace(/الحلقة\s*-\s*(\d+)/g, "الحلقة $1");
    str = str.replace(/\s+/g, ' ').trim();
    
    if (/^\d+$/.test(str)) {
        str = "الحلقة " + str;
    }
    return str;
}

function renderEpisodes(episodes, watchedEpId = null) {
    window.currentSeasonEpisodes = episodes || [];
    episodesList.innerHTML = "";
    if (!episodes || episodes.length === 0) {
        episodesList.innerHTML = '<div style="color:#8E8E93;text-align:center;width:100%;grid-column:1/-1;">لا توجد حلقات.</div>';
        return;
    }
    const checkSvg = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="3" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>';

    const defaultPoster = (typeof currentItem !== "undefined" && currentItem && currentItem.style && currentItem.style.image)
        ? currentItem.style.image
        : ((typeof currentItem !== "undefined" && currentItem && currentItem.image) ? currentItem.image : "");

    const fragment = document.createDocumentFragment();

    episodes.forEach((ep, index) => {
        const { progress, isCompleted } = getEpisodeProgress(ep.id);

        const existingDl = (typeof downloadManager !== "undefined" && downloadManager.items) ? downloadManager.items.get(String(ep.id)) : null;
        let dlBtnClass = "ep-download-btn";
        let dlBtnIcon = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M3 16.5v2.25A2.25 2.25 0 005.25 21h13.5A2.25 2.25 0 0021 18.75V16.5M16.5 12L12 16.5m0 0L7.5 12m4.5 4.5V3" /></svg>';

        if (existingDl && existingDl.status === "completed") {
            dlBtnClass += " completed";
            dlBtnIcon = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2.5" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>';
        } else if (existingDl && (existingDl.status === "downloading" || existingDl.status === "queued")) {
            dlBtnClass += " downloading";
        }

        const card = document.createElement("div");
        card.className = "episode-card ios-glow";
        card.dataset.epId = String(ep.id);
        card.dataset.epIndex = String(index);
        
        if (isCompleted) {
            card.classList.add("completed-episode");
        }

        if (watchedEpId && ep.id === watchedEpId && !isCompleted) {
            card.classList.add("currently-watching");
        }

        const cleanEpTitle = cleanEpisodeTitle(ep.title || (index + 1));
        const epImgSrc = ep.image || defaultPoster;

        card.innerHTML = '<div class="ep-thumb">' +
            (epImgSrc ? '<img class="ep-thumb-img" src="' + epImgSrc + '" loading="lazy" decoding="async" alt="" />' : '') +
            (isCompleted ? '<div class="ep-watched" title="تمت المشاهدة">' + checkSvg + '</div>' : "") +
            '<div class="ep-progress" style="' + (progress > 0 ? '' : 'display:none;') + '"><div class="ep-progress-fill" style="width:' + progress + '%"></div></div>' +
            '</div>' +
            '<div class="ep-info">' +
            '<div class="ep-num">' + cleanEpTitle + '</div>' +
            '<div class="ep-name">' + (ep.description || "حلقة") + '</div>' +
            '</div>' +
            '<button class="' + dlBtnClass + ' ios-glow" title="تحميل ' + cleanEpTitle + '">' +
            dlBtnIcon +
            '</button>';

        fragment.appendChild(card);
    });

    episodesList.appendChild(fragment);

    if (episodes && episodes.length > 0) {
        setTimeout(() => {
            episodes.slice(0, 4).forEach(ep => {
                if (ep && ep.id) fetchEpisodeFiles(ep.id);
            });
        }, 120);
    }

    if (!window._episodesListDelegated) {
        window._episodesListDelegated = true;
        episodesList.addEventListener("click", (e) => {
            const watchedBtn = e.target.closest(".ep-watched");
            if (watchedBtn) {
                e.stopPropagation();
                const card = watchedBtn.closest(".episode-card");
                if (card && card.dataset.epId) toggleEpisodeWatched(card.dataset.epId);
                return;
            }
            const dlBtn = e.target.closest(".ep-download-btn");
            if (dlBtn) {
                e.stopPropagation();
                const card = dlBtn.closest(".episode-card");
                if (card && card.dataset.epIndex) {
                    const ep = (window.currentSeasonEpisodes || [])[parseInt(card.dataset.epIndex, 10)];
                    if (ep) downloadEpisode(ep, currentItem ? currentItem.title : "مسلسل", currentPlayingSeasonTitle);
                }
                return;
            }
            const card = e.target.closest(".episode-card");
            if (card && card.dataset.epIndex) {
                const ep = (window.currentSeasonEpisodes || [])[parseInt(card.dataset.epIndex, 10)];
                if (ep) {
                    const cleanEpTitle = cleanEpisodeTitle(ep.title || (parseInt(card.dataset.epIndex, 10) + 1));
                    openPlayer((currentItem ? currentItem.title : "") + " - " + cleanEpTitle, ep.id);
                }
            }
        });
    }

    if (watchedEpId) {
        const activeCard = episodesList.querySelector('.episode-card[data-ep-id="' + watchedEpId + '"]');
        if (activeCard && !activeCard.classList.contains("completed-episode")) {
            setTimeout(() => {
                activeCard.scrollIntoView({ behavior: "smooth", block: "center" });
            }, 300);
        }
    }
}

async function loadEpisodes(showId, seasonId, watchedEpId = null) {
    const epScroll = document.getElementById("episodesScrollContainer");
    if (epScroll) epScroll.scrollTop = 0;

    const cacheKey = String(showId) + "_" + (seasonId ? String(seasonId) : "all");
    if (episodesMemoryCache.has(cacheKey)) {
        renderEpisodes(episodesMemoryCache.get(cacheKey), watchedEpId);
        return;
    }

    episodesList.innerHTML = '<div style="color:#8E8E93;text-align:center;width:100%;grid-column:1/-1;padding:40px 0;">جاري التحميل...</div>';
    try {
        const episodes = await fetchSeasonEpisodes(showId, seasonId);
        renderEpisodes(episodes, watchedEpId);
    } catch (e) {
        episodesList.innerHTML = '<div style="color:#FF3B30;text-align:center;width:100%;grid-column:1/-1;padding:40px 0;">فشل تحميل الحلقات.</div>';
    }
}

bindPlayerButton(document.getElementById("epBackButton"), () => document.body.classList.remove("eps-open"));

const modalOverlay = document.getElementById("modalOverlay");
const modalBox = document.getElementById("modalBox");
document.getElementById("searchMenuBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    modalOverlay.classList.add("active");
    modalBox.style.transformOrigin = "top left";
    document.getElementById("settingsSection").style.display = "block";
});
document.getElementById("detailsMenuBtn").addEventListener("click", (e) => {
    e.stopPropagation();
    modalOverlay.classList.add("active");
    modalBox.style.transformOrigin = "top left";
    document.getElementById("settingsSection").style.display = "block";
});
document.getElementById("modalCloseBtn").addEventListener("click", () => modalOverlay.classList.remove("active"));
modalOverlay.addEventListener("click", (e) => { if (e.target === modalOverlay) modalOverlay.classList.remove("active"); });

document.getElementById("perfToggle").addEventListener("change", (e) => {
    if (e.target.checked) {
        document.body.classList.add("perf-mode");
        localStorage.setItem(PERF_KEY, "true");
    } else {
        document.body.classList.remove("perf-mode");
        localStorage.setItem(PERF_KEY, "false");
    }
});

document.getElementById("skipIntroToggle").addEventListener("change", (e) => {
    localStorage.setItem(SKIP_INTRO_KEY, e.target.checked);
});
document.getElementById("skipOutroToggle").addEventListener("change", (e) => {
    localStorage.setItem(SKIP_OUTRO_KEY, e.target.checked);
});
document.getElementById("skipCutsToggle").addEventListener("change", (e) => {
    localStorage.setItem(SKIP_CUTS_KEY, e.target.checked);
});

const resetSettingsBtn = document.getElementById("resetSettingsBtn");
if (resetSettingsBtn) {
    resetSettingsBtn.addEventListener("click", () => {
        try {
            localStorage.removeItem("preferred_download_quality");
            localStorage.removeItem("remember_download_quality");
            localStorage.removeItem(PERF_KEY);
            localStorage.removeItem(SKIP_INTRO_KEY);
            localStorage.removeItem(SKIP_OUTRO_KEY);
            localStorage.removeItem(SKIP_CUTS_KEY);
            localStorage.removeItem(SUB_SETTINGS_KEY);
            localStorage.removeItem(CUSTOM_FONT_KEY);
            
            document.body.classList.remove("perf-mode");
            const perfToggle = document.getElementById("perfToggle");
            if (perfToggle) perfToggle.checked = false;
            const skipIntro = document.getElementById("skipIntroToggle");
            if (skipIntro) skipIntro.checked = false;
            const skipOutro = document.getElementById("skipOutroToggle");
            if (skipOutro) skipOutro.checked = false;
            const skipCuts = document.getElementById("skipCutsToggle");
            if (skipCuts) skipCuts.checked = false;
        } catch (e) {}
        showToast("تمت استعادة الإعدادات الافتراضية");
    });
}

const playerScreen = document.getElementById("player-screen");
const playerVideoArea = document.getElementById("playerVideoArea");
const playerControls = document.getElementById("playerControls");
const centerPlayIcon = document.getElementById("centerPlayIcon");
const centerPlayIconPlay = document.getElementById("centerPlayIconPlay");
const centerPlayIconPause = document.getElementById("centerPlayIconPause");
const playPauseBtn = document.getElementById("playPauseBtn");
const playIcon = document.getElementById("playIcon");
const pauseIcon = document.getElementById("pauseIcon");
const progressFill = document.getElementById("progressFill");
const progressThumb = document.getElementById("progressThumb");
const currentTimeText = document.getElementById("currentTimeText");
const durationTimeText = document.getElementById("durationTimeText");
const progressBar = document.getElementById("progressBar");
const progressMarkers = document.getElementById("progressMarkers");
const playerBackdrop = document.getElementById("playerBackdrop");
const playerTitle = document.getElementById("playerTitle");
const realVideo = document.getElementById("realVideo");
const subtitleBtn = document.getElementById("subtitleBtn");
const settingsBtn = document.getElementById("settingsBtn");
const settingsMenu = document.getElementById("settingsMenu");
const playerLoader = document.getElementById("playerLoader");
const skipLeft = document.getElementById("skipLeft");
const skipRight = document.getElementById("skipRight");
const speedIndicator = document.getElementById("speedIndicator");
const downloadPlayerBtn = document.getElementById("downloadPlayerBtn");
const qualityRow = document.getElementById("qualityRow");
const qualityOptions = document.getElementById("qualityOptions");
const skipSegmentBtn = document.getElementById("skipSegmentBtn");
const skipSegmentText = document.getElementById("skipSegmentText");

let isPlaying = false,
    currentTime = 0,
    duration = 0,
    hideControlsTimeout, isDragging = false;
let subtitlesEnabled = false;
let siteCues = [];
let customCues = [];
let activeCues = [];
let currentSubSource = "site";
let lastSaveTime = 0;
let currentPlayingEpId = null;
let availableVideos = [];
let currentVideoUrl = "";
let hasSeeked = false;

let videoMarkers = { intro: null, outro: null, cuts: [] };
let currentActiveSegment = null;
let currentSegmentType = null;
let isSkippingNow = false;

root.style.setProperty("--sub-size", "20px");
root.style.setProperty("--sub-bg", "rgba(0,0,0,0.6)");
root.style.setProperty("--sub-color", "#ffffff");
root.style.setProperty("--sub-font", "'Readex Pro', sans-serif");
root.style.setProperty("--sub-stroke", "none");

function parseTimeToSeconds(time, assumeMs = false) {
    if (time === null || time === undefined) return 0;
    if (typeof time === "number") {
        if (assumeMs || time > 10000) return time / 1000;
        return time;
    }
    if (typeof time === "string") {
        if (!isNaN(time) && time.trim() !== "") {
            const num = parseFloat(time);
            if (assumeMs || num > 10000) return num / 1000;
            return num;
        }
        const parts = time.split(":");
        let seconds = 0;
        if (parts.length === 3) {
            seconds += parseFloat(parts[0]) * 3600;
            seconds += parseFloat(parts[1]) * 60;
            seconds += parseFloat(parts[2].replace(",", "."));
        } else if (parts.length === 2) {
            seconds += parseFloat(parts[0]) * 60;
            seconds += parseFloat(parts[1].replace(",", "."));
        }
        return seconds;
    }
    return 0;
}

function timeToSeconds(t) {
    return parseTimeToSeconds(t);
}

function parseMarker(m, assumeMs = false) {
    if (!m) return null;
    const startRaw = m.start ?? m.from ?? m.begin ?? m.startTime;
    const endRaw = m.end ?? m.to ?? m.finish ?? m.endTime;
    
    const start = parseTimeToSeconds(startRaw, assumeMs);
    const end = parseTimeToSeconds(endRaw, assumeMs);
    
    if (!isNaN(start) && !isNaN(end) && end > start) {
        return { start, end };
    }
    return null;
}

function extractMarkers(data) {
    const result = { intro: null, outro: null, cuts: [] };
    if (!data) return result;

    const pa = data.parental_access || data.skip_times || data.chapters || data.markers || {};
    
    const lengthInSec = data.length || data.duration || 0;
    let assumeMs = false;
    if (lengthInSec > 0 && pa.intro && pa.intro.end > lengthInSec) assumeMs = true;
    if (!assumeMs && lengthInSec > 0 && pa.outro && pa.outro.end > lengthInSec) assumeMs = true;
    
    const introRaw = pa.intro || pa.opening || pa.op || data.intro || data.opening || data.op;
    if (introRaw) {
        const target = Array.isArray(introRaw) ? introRaw[0] : introRaw;
        const m = parseMarker(target, assumeMs);
        if (m) result.intro = m;
    }

    const outroRaw = pa.outro || pa.ending || pa.ed || data.outro || data.ending || data.ed;
    if (outroRaw) {
        const target = Array.isArray(outroRaw) ? outroRaw[0] : outroRaw;
        const m = parseMarker(target, assumeMs);
        if (m) result.outro = m;
    }

    let rawCuts = [];
    if (pa.levels && Array.isArray(pa.levels)) {
        pa.levels.forEach(level => {
            if (Array.isArray(level.cuts)) rawCuts = rawCuts.concat(level.cuts);
        });
    }
    if (Array.isArray(pa.cuts)) rawCuts = rawCuts.concat(pa.cuts);
    if (Array.isArray(data.cuts)) rawCuts = rawCuts.concat(data.cuts);
    if (Array.isArray(pa.recaps)) rawCuts = rawCuts.concat(pa.recaps);
    if (Array.isArray(data.recaps)) rawCuts = rawCuts.concat(data.recaps);
    if (Array.isArray(data.segments)) rawCuts = rawCuts.concat(data.segments);

    rawCuts.forEach(c => {
        const m = parseMarker(c, assumeMs);
        if (m) result.cuts.push(m);
    });

    result.cuts.sort((a, b) => a.start - b.start);
    return result;
}

function helperSaveMarkers(epId, markersObj) {
    if (!markersObj) return;
    const normEpId = String(epId).replace(/^local_/, "");
    const jsonStr = typeof markersObj === "string" ? markersObj : JSON.stringify(markersObj);
    
    try {
        localStorage.setItem("slate_download_markers_" + normEpId, jsonStr);
        localStorage.setItem("slate_download_markers_local_" + normEpId, jsonStr);
        localStorage.setItem("slate_ep_markers_" + normEpId, jsonStr);
        localStorage.setItem("slate_ep_markers_local_" + normEpId, jsonStr);
        localStorage.setItem("slate_download_markers_" + epId, jsonStr);
        localStorage.setItem("slate_ep_markers_" + epId, jsonStr);
    } catch (e) {}

    if (window.AndroidNative && window.AndroidNative.saveLocalMarkersJson) {
        try {
            window.AndroidNative.saveLocalMarkersJson(normEpId, jsonStr);
            if (epId !== normEpId) {
                window.AndroidNative.saveLocalMarkersJson(String(epId), jsonStr);
            }
        } catch (e) {}
    }
}

function helperLoadMarkers(epId) {
    const normEpId = String(epId).replace(/^local_/, "");
    const keys = [
        "slate_download_markers_" + epId,
        "slate_ep_markers_" + epId,
        "slate_download_markers_" + normEpId,
        "slate_ep_markers_" + normEpId,
        "slate_download_markers_local_" + normEpId,
        "slate_ep_markers_local_" + normEpId
    ];

    for (let i = 0; i < keys.length; i++) {
        const s = localStorage.getItem(keys[i]);
        if (s && s !== "{}" && s !== "null") {
            try {
                const parsed = JSON.parse(s);
                if (parsed && (parsed.intro || parsed.outro || (parsed.cuts && parsed.cuts.length > 0))) {
                    return parsed;
                }
            } catch (e) {}
        }
    }

    if (window.AndroidNative && window.AndroidNative.getLocalMarkersJson) {
        try {
            const nativeJson = window.AndroidNative.getLocalMarkersJson(normEpId) || window.AndroidNative.getLocalMarkersJson(String(epId));
            if (nativeJson && nativeJson !== "{}" && nativeJson !== "null") {
                const parsed = typeof nativeJson === "string" ? JSON.parse(nativeJson) : nativeJson;
                const m = extractMarkers(parsed);
                if (m && (m.intro || m.outro || (m.cuts && m.cuts.length > 0))) {
                    helperSaveMarkers(normEpId, m);
                    return m;
                }
            }
        } catch (e) {}
    }

    return null;
}

function parseSubtitleText(text) {
    let parsedCues = [];
    if (!text) return parsedCues;
    text = text.replace(/\r\n/g, "\n").replace(/\r/g, "\n");

    if (text.includes("[Events]") && text.includes("Dialogue:")) {
        const lines = text.split("\n");
        lines.forEach(line => {
            if (line.startsWith("Dialogue:")) {
                const parts = line.split(",");
                if (parts.length >= 10) {
                    const start = timeToSeconds(parts[1].trim());
                    const end = timeToSeconds(parts[2].trim());
                    let subText = parts.slice(9).join(",");
                    subText = subText.replace(/\{.*?\}/g, "");
                    subText = subText.replace(/\\N/g, "\n").replace(/\\n/g, "\n");
                    if (subText.trim() !== "") parsedCues.push({ start, end, text: subText.trim() });
                }
            }
        });
        return parsedCues;
    }

    const lines = text.split("\n");
    const timeRegex = /(\d{1,2}:\d{2}:\d{2}[.,]\d{3}|\d{1,2}:\d{2}[.,]\d{3})\s*-->\s*(\d{1,2}:\d{2}:\d{2}[.,]\d{3}|\d{1,2}:\d{2}[.,]\d{3})/;
    let currentCue = null;
    let currentText = [];

    for (let i = 0; i < lines.length; i++) {
        const line = lines[i];
        const match = line.match(timeRegex);

        if (match) {
            if (currentCue && currentText.length > 0) {
                currentCue.text = currentText.join("\n").replace(/<[^>]*>/g, "").replace(/\{[^}]*\}/g, "").trim();
                if (currentCue.text) parsedCues.push(currentCue);
            }

            currentCue = {
                start: timeToSeconds(match[1].replace(",", ".")),
                end: timeToSeconds(match[2].replace(",", "."))
            };
            currentText = [];
        } else if (currentCue) {
            if (line.trim() !== "") {
                if (!/^\d+$/.test(line.trim())) {
                    currentText.push(line);
                }
            }
        }
    }

    if (currentCue && currentText.length > 0) {
        currentCue.text = currentText.join("\n").replace(/<[^>]*>/g, "").replace(/\{[^}]*\}/g, "").trim();
        if (currentCue.text) parsedCues.push(currentCue);
    }

    return parsedCues;
}

async function loadSiteSubtitles(vttUrl) {
    try {
        const res = await fetch(vttUrl);
        let text = await res.text();
        siteCues = parseSubtitleText(text);
        if (siteCues.length > 0) {
            subtitleBtn.style.display = "flex";
            if (currentSubSource === "site") {
                subtitlesEnabled = true;
                subtitleBtn.classList.add("active");
                activeCues = siteCues;
            }
        }
    } catch (e) { console.error("VTT Parse Error", e); }
}

function isArabic(text) {
    const arabicRegex = /[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF\uFB50-\uFDFF\uFE70-\uFEFF]/;
    return arabicRegex.test(text);
}

function updateSubtitle() {
    if (!subtitlesEnabled || activeCues.length === 0) {
        subTextEl.style.visibility = "hidden";
        subTextEl.style.opacity = "0";
        return;
    }
    const t = realVideo.currentTime;
    const active = activeCues.find(c => t >= c.start && t <= c.end);
    if (active) {
        const formattedText = active.text.replace(/\n/g, "<br>");
        const dir = isArabic(active.text) ? "rtl" : "ltr";
        if (subTextEl.innerHTML !== formattedText) {
            subTextEl.innerHTML = formattedText;
            subTextEl.dir = dir;
        }
        subTextEl.style.visibility = "visible";
        subTextEl.style.opacity = "1";
    } else {
        subTextEl.style.visibility = "hidden";
        subTextEl.style.opacity = "0";
    }
}

function renderMarkers() {
    progressMarkers.innerHTML = "";
    const dur = realVideo.duration;
    if (!dur || isNaN(dur) || dur === 0) return;

    function addMarker(start, end, className) {
        const m = document.createElement("div");
        m.className = "marker " + className;
        const leftPct = (start / dur) * 100;
        const widthPct = ((end - start) / dur) * 100;
        m.style.left = leftPct + "%";
        m.style.width = Math.max(widthPct, 0.3) + "%";
        m.dataset.start = start;
        m.dataset.end = end;
        progressMarkers.appendChild(m);
        return m;
    }

    if (videoMarkers.intro) {
        const introDur = videoMarkers.intro.end - videoMarkers.intro.start;
        if (introDur / dur <= 0.8) {
            addMarker(videoMarkers.intro.start, videoMarkers.intro.end, "intro");
        } else {
            videoMarkers.intro = null;
        }
    }
    if (videoMarkers.outro) {
        const outroDur = videoMarkers.outro.end - videoMarkers.outro.start;
        if (outroDur / dur <= 0.8) {
            addMarker(videoMarkers.outro.start, videoMarkers.outro.end, "outro");
        } else {
            videoMarkers.outro = null;
        }
    }
    if (videoMarkers.cuts && videoMarkers.cuts.length > 0) {
        videoMarkers.cuts.forEach(c => {
            const cutDur = c.end - c.start;
            if (cutDur / dur <= 0.8) {
                addMarker(c.start, c.end, "cut");
            }
        });
    }

    updateActiveMarkerHighlight();
}

function updateActiveMarkerHighlight() {
    const t = realVideo.currentTime;
    const markers = progressMarkers.querySelectorAll(".marker");
    let found = false;
    markers.forEach(el => {
        const start = parseFloat(el.dataset.start);
        const end = parseFloat(el.dataset.end);
        if (t >= start && t <= end) {
            el.classList.add("active-segment");
            found = true;
        } else {
            el.classList.remove("active-segment");
        }
    });
    if (!found) {
        markers.forEach(el => el.classList.remove("active-segment"));
    }
}

let userPlaybackIntent = "PAUSED";
let isEngineSeeking = false;
let isEngineDragging = false;
let pendingPlayPromise = null;
let lastSkippedCutKey = null;
let lastSkipTimestamp = 0;
let engineSafetyTimer = null;

function updatePlayPauseUI(playing) {
    isPlaying = playing;
    if (playing) {
        playIcon.style.display = "none";
        pauseIcon.style.display = "block";
        centerPlayIconPlay.style.display = "none";
        centerPlayIconPause.style.display = "block";
    } else {
        playIcon.style.display = "block";
        pauseIcon.style.display = "none";
        centerPlayIconPlay.style.display = "block";
        centerPlayIconPause.style.display = "none";
    }
}

let safePlayRetryTimer = null;
function safePlay(retryCount = 0) {
    userPlaybackIntent = "PLAYING";
    updatePlayPauseUI(true);
    if (!realVideo.src) return;
    try {
        const p = realVideo.play();
        if (p && typeof p.then === "function") {
            pendingPlayPromise = p;
            p.then(() => {
                pendingPlayPromise = null;
                if (userPlaybackIntent === "PAUSED") {
                    try { realVideo.pause(); } catch(e) {}
                }
            }).catch(err => {
                pendingPlayPromise = null;
                console.log("Safe play catch:", err);
                if (userPlaybackIntent === "PLAYING" && retryCount < 3 && !isEngineSeeking) {
                    clearTimeout(safePlayRetryTimer);
                    safePlayRetryTimer = setTimeout(() => {
                        if (userPlaybackIntent === "PLAYING" && realVideo.paused && !isEngineSeeking) {
                            safePlay(retryCount + 1);
                        }
                    }, 250);
                }
            });
        }
    } catch (e) {
        console.warn("safePlay error:", e);
    }
}

function safePause() {
    userPlaybackIntent = "PAUSED";
    updatePlayPauseUI(false);
    if (longPressTimer) {
        clearTimeout(longPressTimer);
        longPressTimer = null;
    }
    if (isLongPress) {
        realVideo.playbackRate = 1.0;
        isLongPress = false;
        speedIndicator.classList.remove("show");
    }
    if (pendingPlayPromise) {
        pendingPlayPromise.then(() => {
            if (userPlaybackIntent === "PAUSED") {
                try { realVideo.pause(); } catch(e) {}
            }
        }).catch(() => {});
    } else {
        try { realVideo.pause(); } catch(e) {}
    }
    saveCurrentProgress();
}

let pendingSeekTarget = null;
let seekDebounceTimer = null;
let seekSafetyWatchdog = null;

function executeSeek(targetTime, shouldResumePlay = true) {
    if (!realVideo.src) return;
    const dur = (duration && !isNaN(duration) && duration > 0) ? duration : (realVideo.duration || 0);
    if (dur <= 0 || isNaN(dur) || !isFinite(targetTime)) return;
    
    const maxSeek = (dur > 2) ? Math.max(0, dur - 0.5) : dur;
    const clampedTime = Math.max(0, Math.min(maxSeek, targetTime));
    
    isEngineSeeking = true;
    isSeeking = true;
    currentTime = clampedTime;
    updatePlayerUI();
    
    if (shouldResumePlay && userPlaybackIntent !== "PAUSED") {
        userPlaybackIntent = "PLAYING";
        updatePlayPauseUI(true);
    }

    if (playerLoader) playerLoader.style.display = "block";

    clearTimeout(seekSafetyWatchdog);
    clearTimeout(engineSafetyTimer);

    try {
        realVideo.currentTime = clampedTime;
    } catch (e) {
        console.warn("Seek error:", e);
    }

    // Safety watchdog: If network is slow or seek takes time, unblock loader after 4s without corrupting currentTime
    seekSafetyWatchdog = setTimeout(() => {
        isEngineSeeking = false;
        isSeeking = false;
        if (playerLoader) playerLoader.style.display = "none";
        if (userPlaybackIntent === "PLAYING" && realVideo.paused) {
            safePlay();
        }
    }, 4000);
}

function safeSeek(targetTime, shouldResumePlay = true) {
    pendingSeekTarget = null;
    clearTimeout(seekDebounceTimer);
    executeSeek(targetTime, shouldResumePlay);
}

function checkAutoSkip() {
    if (isEngineSeeking || isEngineDragging || isDragging) return;
    const dur = realVideo.duration;
    if (!dur || isNaN(dur) || dur === 0) return;

    const skipIntro = localStorage.getItem(SKIP_INTRO_KEY) === "true";
    const skipOutro = localStorage.getItem(SKIP_OUTRO_KEY) === "true";
    const skipCuts = localStorage.getItem(SKIP_CUTS_KEY) === "true";

    let segmentEnd = null;
    let segmentType = null;
    let segmentKey = null;

    const currentT = realVideo.currentTime;
    const now = Date.now();

    if (videoMarkers.intro) {
        const introDur = videoMarkers.intro.end - videoMarkers.intro.start;
        if (introDur / dur <= 0.8 && currentT >= videoMarkers.intro.start && currentT < videoMarkers.intro.end - 0.5) {
            segmentEnd = videoMarkers.intro.end;
            segmentType = "intro";
            segmentKey = "intro_" + videoMarkers.intro.start + "_" + videoMarkers.intro.end;
        }
    }

    if (!segmentEnd && videoMarkers.outro) {
        const outroDur = videoMarkers.outro.end - videoMarkers.outro.start;
        if (outroDur / dur <= 0.8 && currentT >= videoMarkers.outro.start && currentT < videoMarkers.outro.end - 0.5) {
            segmentEnd = videoMarkers.outro.end;
            segmentType = "outro";
            segmentKey = "outro_" + videoMarkers.outro.start + "_" + videoMarkers.outro.end;
        }
    }

    if (!segmentEnd && videoMarkers.cuts && videoMarkers.cuts.length > 0) {
        for (let i = 0; i < videoMarkers.cuts.length; i++) {
            const c = videoMarkers.cuts[i];
            const cutDur = c.end - c.start;
            if (cutDur / dur > 0.8) continue;
            if (currentT >= c.start && currentT < c.end - 0.3) {
                segmentEnd = c.end;
                segmentType = "cut";
                segmentKey = "cut_" + i + "_" + c.start + "_" + c.end;
                break;
            }
        }
    }

    if (segmentEnd !== null && segmentType !== null) {
        const shouldAutoSkip = (segmentType === "intro" && skipIntro) ||
            (segmentType === "outro" && skipOutro) ||
            (segmentType === "cut" && skipCuts);

        if (shouldAutoSkip) {
            if (lastSkippedCutKey === segmentKey && (now - lastSkipTimestamp < 2000)) {
                return;
            }
            lastSkippedCutKey = segmentKey;
            lastSkipTimestamp = now;

            skipSegmentBtn.classList.add("hidden");
            const targetSec = Math.min(dur, segmentEnd + 0.3);
            safeSeek(targetSec, true);
        } else {
            skipSegmentBtn.classList.remove("hidden");
            skipSegmentBtn.className = "skip-segment-btn ios-glow";
            if (segmentType === "intro") skipSegmentBtn.classList.add("intro-skip");
            else if (segmentType === "outro") skipSegmentBtn.classList.add("outro-skip");
            else if (segmentType === "cut") skipSegmentBtn.classList.add("cut-skip");

            const labels = {
                intro: "تخطي المقدمة",
                outro: "تخطي النهاية",
                cut: "تخطي المشهد"
            };
            skipSegmentText.textContent = labels[segmentType] || "تخطي";

            skipSegmentBtn.onclick = (e) => {
                e.stopPropagation();
                if (segmentEnd !== null) {
                    lastSkippedCutKey = segmentKey;
                    lastSkipTimestamp = Date.now();
                    skipSegmentBtn.classList.add("hidden");
                    const targetSec = Math.min(dur, segmentEnd + 0.3);
                    safeSeek(targetSec, true);
                }
            };
        }
    } else {
        skipSegmentBtn.classList.add("hidden");
    }

    updateActiveMarkerHighlight();
}

async function openPlayer(title, epId, customPoster = null) {
    if (!epId) {
        alert("تعذر العثور على رابط لهذا الفيديو.");
        return;
    }
    const normEpId = String(epId).replace(/^local_/, "");
    currentPlayingEpId = normEpId;

    if (window.AndroidNative) {
        if (typeof window.AndroidNative.setScreenOrientation === 'function') {
            window.AndroidNative.setScreenOrientation(true);
        }
        if (typeof window.AndroidNative.setFullscreen === 'function') {
            window.AndroidNative.setFullscreen(true);
        }
    }

    playerTitle.textContent = title;
    playerScreen.classList.add("active");

    try { realVideo.playbackRate = 1.0; } catch (e) {}

    let openPoster = customPoster;
    if (!openPoster && typeof downloadManager !== "undefined" && downloadManager.items) {
        const dlItem = downloadManager.items.get(normEpId) || downloadManager.items.get(String(epId));
        if (dlItem && dlItem.poster) openPoster = dlItem.poster;
    }
    if (!openPoster && typeof currentItem !== "undefined" && currentItem) {
        if (currentItem.style && currentItem.style.image) openPoster = currentItem.style.image;
        else if (currentItem.image) openPoster = currentItem.image;
    }
    if (!openPoster && typeof currentItem !== "undefined" && currentItem && currentItem.id) {
        openPoster = localStorage.getItem("slate_show_poster_" + String(currentItem.id)) || "";
    }
    if (!openPoster) {
        openPoster = localStorage.getItem("slate_ep_poster_" + normEpId)
            || localStorage.getItem("slate_download_poster_" + normEpId)
            || localStorage.getItem("slate_download_poster_" + String(epId))
            || "";
    }

    if (openPoster) {
        try { 
            localStorage.setItem("slate_ep_poster_" + normEpId, openPoster); 
            localStorage.setItem("slate_download_poster_" + normEpId, openPoster);
            if (typeof currentItem !== "undefined" && currentItem && currentItem.id) {
                localStorage.setItem("slate_show_poster_" + String(currentItem.id), openPoster);
            }
        } catch (e) {}
    }

    // Ensure fallback currentItem so operations from Downloads screen don't crash
    if ((typeof currentItem === "undefined" || !currentItem) && typeof downloadManager !== "undefined" && downloadManager.items) {
        const dlItem = downloadManager.items.get(normEpId) || downloadManager.items.get(String(epId));
        if (dlItem) {
            currentItem = {
                id: dlItem.folder || normEpId,
                title: dlItem.title || title,
                image: openPoster,
                type: (dlItem.folder && dlItem.folder.includes("Series")) ? "EPISODE" : "MOVIE"
            };
            if (!playerTitle.textContent && dlItem.title) {
                playerTitle.textContent = dlItem.title;
            }
        }
    }

    isPlaying = false;
    playIcon.style.display = "block";
    pauseIcon.style.display = "none";
    centerPlayIconPlay.style.display = "block";
    centerPlayIconPause.style.display = "none";
    centerPlayIcon.classList.remove("hidden-controls");
    playerControls.classList.remove("hidden-controls");
    playerLoader.style.display = "block";
    realVideo.src = "";
    realVideo.autoplay = true;
    
    realVideo.addEventListener("loadeddata", () => {
        realVideo.play().catch(() => {
            realVideo.muted = true;
            realVideo.play().then(() => { realVideo.muted = false; }).catch(() => {});
        });
    }, { once: true });
    
    progressMarkers.innerHTML = "";
    subTextEl.style.visibility = "hidden";
    subTextEl.style.opacity = "0";
    
    siteCues = [];
    customCues = [];
    activeCues = [];
    subtitlesEnabled = false;
    currentSubSource = "site";
    updateSubSourceUI();
    document.getElementById("subSourceContainer").style.display = "none";
    document.getElementById("customSubName").textContent = "";
    subtitleBtn.style.display = "none";
    subtitleBtn.classList.remove("active");
    hasSeeked = false;
    videoMarkers = { intro: null, outro: null, cuts: [] };
    currentActiveSegment = null;
    currentSegmentType = null;
    skipSegmentBtn.classList.add("hidden");

    try {
        const dlItem = downloadManager.items.get(String(epId));
        const isLocallyDownloaded = (window.AndroidNative && window.AndroidNative.isDownloaded && window.AndroidNative.isDownloaded(String(epId))) || (dlItem && dlItem.status === "completed");

        if (isLocallyDownloaded) {
            qualityRow.style.display = "none";
            const numericEpId = String(epId).replace(/^local_/, "");
            let loaded = helperLoadMarkers(epId);

            if (loaded) {
                videoMarkers = loaded;
            } else {
                videoMarkers = { intro: null, outro: null, cuts: [] };
            }

            const hasAnyMarker = videoMarkers && (videoMarkers.intro || videoMarkers.outro || (videoMarkers.cuts && videoMarkers.cuts.length > 0));

            if (!hasAnyMarker && numericEpId && /^\d+$/.test(numericEpId)) {
                const localMarkerUrl = (window.AndroidNative && window.AndroidNative.getLocalVideoUrl) ? window.AndroidNative.getLocalVideoUrl(numericEpId).replace("/video?", "/marker?") : null;
                if (localMarkerUrl) {
                    try {
                        const r = await fetch(localMarkerUrl);
                        const d = await r.json();
                        if (d) {
                            const m = extractMarkers(d);
                            if (m && (m.intro || m.outro || (m.cuts && m.cuts.length > 0))) {
                                videoMarkers = m;
                                helperSaveMarkers(epId, videoMarkers);
                            }
                        }
                    } catch (e) {}
                }

                if ((!videoMarkers.intro && !videoMarkers.outro && (!videoMarkers.cuts || videoMarkers.cuts.length === 0)) && navigator.onLine) {
                    playerLoader.style.display = "block";
                    try {
                        const fetchPromise = fetch("/files?ep_id=" + numericEpId).then(r => r.json());
                        const timeoutPromise = new Promise(resolve => setTimeout(() => resolve(null), 1200));
                        const data = await Promise.race([fetchPromise, timeoutPromise]);
                        if (data) {
                            const fetchedMarkers = extractMarkers(data);
                            if (fetchedMarkers && (fetchedMarkers.intro || fetchedMarkers.outro || (fetchedMarkers.cuts && fetchedMarkers.cuts.length > 0))) {
                                videoMarkers = fetchedMarkers;
                                helperSaveMarkers(epId, videoMarkers);
                            }
                            if (data.poster || (data.item && data.item.image)) {
                                const p = data.poster || (data.item && data.item.image);
                                try {
                                    localStorage.setItem("slate_download_poster_" + epId, p);
                                    localStorage.setItem("slate_ep_poster_" + epId, p);
                                    localStorage.setItem("slate_download_poster_" + numericEpId, p);
                                } catch (e) {}
                            }
                        }
                    } catch (e) {
                        console.log("Offline or fast fallback for downloaded markers:", e);
                    }
                }
            }

            renderMarkers();
            checkAutoSkip();

            const localVideoUrl = (window.AndroidNative && window.AndroidNative.getLocalVideoUrl) ? window.AndroidNative.getLocalVideoUrl(String(epId)) : ("https://local-download/" + epId + "/video.mp4");
            const localSubUrl = (window.AndroidNative && window.AndroidNative.getLocalSubUrl) ? window.AndroidNative.getLocalSubUrl(String(epId)) : ("https://local-download/" + epId + "/subtitle.vtt");

            currentVideoUrl = localVideoUrl;
            realVideo.src = currentVideoUrl;
            realVideo.load();
            safePlay();

            loadSiteSubtitles(localSubUrl);
        } else {
            console.log("[Diagnostic openPlayer] Requesting online files for epId:", epId, "Title:", title);
            let data = episodesFilesCache.get(String(epId)) || null;
            if (!data) {
                try {
                    data = await fetchEpisodeFiles(epId);
                } catch (netErr) {
                    console.warn("[Diagnostic openPlayer] Fetch online stream error:", netErr);
                }
            }

            // Fallback: If movie showId was passed instead of episodeId, check if currentItem has episodes
            if ((!data || !data.videos || data.videos.length === 0) && typeof currentItem !== "undefined" && currentItem && currentItem.episodes && currentItem.episodes.length > 0) {
                const altEpId = currentItem.episodes[0].id;
                if (altEpId && String(altEpId) !== String(epId)) {
                    console.log("[Diagnostic openPlayer] Retrying /files with alternate episode id:", altEpId);
                    try {
                        const resAlt = await fetch("/files?ep_id=" + altEpId);
                        const dataAlt = await resAlt.json();
                        if (dataAlt && dataAlt.videos && dataAlt.videos.length > 0) {
                            data = dataAlt;
                            currentPlayingEpId = String(altEpId);
                        }
                    } catch (eAlt) {
                        console.warn("[Diagnostic openPlayer] Alt fetch failed:", eAlt);
                    }
                }
            }

            console.log("[Diagnostic openPlayer] /files response:", data);
            console.log("[Diagnostic openPlayer] Videos available count:", data?.videos?.length || 0);

            if (data && data.videos && data.videos.length > 0) {
                videoMarkers = extractMarkers(data);
                helperSaveMarkers(epId, videoMarkers);
                
                renderMarkers();
                checkAutoSkip();

                qualityOptions.innerHTML = "";
                availableVideos = data.videos || [];
                availableVideos.forEach(v => {
                    if (v.url && !v.url.startsWith("http://") && !v.url.startsWith("https://")) {
                        v.url = "https://cinema.albox.co" + (v.url.startsWith("/") ? "" : "/") + v.url;
                    }
                });
                qualityRow.style.display = "flex";

                availableVideos.forEach(v => {
                    const btn = document.createElement("button");
                    btn.className = "opt-btn";
                    const qLabel = v.quality ? (String(v.quality).replace(/p$/i, "") + "p") : "Auto";
                    btn.textContent = qLabel;
                    btn.addEventListener("click", (e) => {
                        e.stopPropagation();
                        changeQuality(v.url, btn);
                    });
                    qualityOptions.appendChild(btn);
                });

                const bestQ = availableVideos.sort((a, b) => (parseInt(b.quality) || 0) - (parseInt(a.quality) || 0))[0];
                currentVideoUrl = bestQ.url;
                console.log("[Diagnostic openPlayer] Selected best video url:", currentVideoUrl);
                realVideo.src = bestQ.url;
                realVideo.load();
                safePlay();

                const activeBtn = [...qualityOptions.children].find(b => b.textContent === bestQ.quality);
                if (activeBtn) activeBtn.classList.add("active");

                if (data.subtitles && data.subtitles.length > 0 && data.subtitles[0].vtt) {
                    let vtt = data.subtitles[0].vtt;
                    let fullVttUrl = vtt.startsWith("http") ? vtt : ("https://cinema.albox.co" + (vtt.startsWith("/") ? "" : "/") + vtt);
                    loadSiteSubtitles(fullVttUrl);
                }
            } else if (window.AndroidNative && window.AndroidNative.isDownloaded && window.AndroidNative.isDownloaded(String(epId))) {
                qualityRow.style.display = "none";
                let loaded = helperLoadMarkers(epId);
                if (loaded) {
                    videoMarkers = loaded;
                } else {
                    videoMarkers = { intro: null, outro: null, cuts: [] };
                }
                renderMarkers();
                checkAutoSkip();
                const localVideoUrl = (window.AndroidNative && window.AndroidNative.getLocalVideoUrl) ? window.AndroidNative.getLocalVideoUrl(String(epId)) : ("https://local-download/" + epId + "/video.mp4");
                const localSubUrl = (window.AndroidNative && window.AndroidNative.getLocalSubUrl) ? window.AndroidNative.getLocalSubUrl(String(epId)) : ("https://local-download/" + epId + "/subtitle.vtt");

                currentVideoUrl = localVideoUrl;
                realVideo.src = currentVideoUrl;
                realVideo.load();
                safePlay();
                loadSiteSubtitles(localSubUrl);
            } else {
                qualityRow.style.display = "none";
                playerLoader.style.display = "none";
                showToast("لا يوجد رابط مشاهدة متاح لهذا المحتوى");
            }
        }

        realVideo.addEventListener("loadedmetadata", function onMeta() {
            const dur = realVideo.duration;
            if (dur && !isNaN(dur) && dur > 0) {
                if (videoMarkers.intro) {
                    const introDur = videoMarkers.intro.end - videoMarkers.intro.start;
                    if (introDur / dur > 0.8) {
                        videoMarkers.intro = null;
                    }
                }
                if (videoMarkers.outro) {
                    const outroDur = videoMarkers.outro.end - videoMarkers.outro.start;
                    if (outroDur / dur > 0.8) {
                        videoMarkers.outro = null;
                    }
                }
                videoMarkers.cuts = videoMarkers.cuts.filter(c => (c.end - c.start) / dur <= 0.8);
            }
            renderMarkers();
            checkAutoSkip();

            if (!hasSeeked) {
                const savedSec = parseFloat(localStorage.getItem("slate_ep_progress_" + epId) || "0");
                const watched = getHistoryItem(epId);
                const targetSec = (savedSec > 3 && !isNaN(savedSec) && isFinite(savedSec)) ? savedSec : (watched && watched.currentTime > 3 && !isNaN(watched.currentTime) && isFinite(watched.currentTime) ? watched.currentTime : 0);
                if (targetSec > 3 && dur && !isNaN(dur) && isFinite(dur) && targetSec < dur - 10) {
                    hasSeeked = true;
                    safeSeek(targetSec, true);
                }
            }

            realVideo.removeEventListener("loadedmetadata", onMeta);
        }, { once: true });

    } catch (e) {
        console.error(e);
        playerLoader.style.display = "none";
        alert("حدث خطأ أثناء جلب الفيديو.");
    }
}

function changeQuality(url, btn) {
    if (!url) return;
    if (!url.startsWith("http://") && !url.startsWith("https://")) {
        url = "https://cinema.albox.co" + (url.startsWith("/") ? "" : "/") + url;
    }
    if (url === currentVideoUrl) return;
    const t = realVideo.currentTime;
    const wasPlaying = (userPlaybackIntent === "PLAYING") || !realVideo.paused;

    currentVideoUrl = url;
    realVideo.src = url;
    realVideo.load();
    playerLoader.style.display = "block";
    
    realVideo.addEventListener("canplay", function onQCanPlay() {
        realVideo.removeEventListener("canplay", onQCanPlay);
        if (t > 0) {
            safeSeek(t, wasPlaying);
        } else if (wasPlaying) {
            safePlay();
        }
        playerLoader.style.display = "none";
    }, { once: true });

    document.querySelectorAll("#qualityOptions .opt-btn").forEach(b => b.classList.remove("active"));
    btn.classList.add("active");
}

document.getElementById("subUpload").addEventListener("change", function(e) {
    const file = e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = function(evt) {
        customCues = parseSubtitleText(evt.target.result);
        if (customCues.length > 0) {
            document.getElementById("subSourceContainer").style.display = "flex";
            document.getElementById("customSubName").textContent = file.name;

            currentSubSource = "custom";
            updateSubSourceUI();
            activeCues = customCues;
            subtitlesEnabled = true;
            subtitleBtn.style.display = "flex";
            subtitleBtn.classList.add("active");
            updateSubtitle();
            alert("تم رفع ملف الترجمة المخصص بنجاح! (عدد الجمل: " + customCues.length + ")");
        } else {
            alert("تعذر قراءة ملف الترجمة. تأكد من صيغته (SRT, VTT, ASS).");
        }
    };
    reader.readAsText(file, "UTF-8");
});

function updateSubSourceUI() {
    document.querySelectorAll("[data-subsource]").forEach(btn => {
        btn.classList.toggle("active", btn.dataset.subsource === currentSubSource);
    });
}

document.querySelectorAll("[data-subsource]").forEach(btn => {
    btn.addEventListener("click", (e) => {
        e.stopPropagation();
        currentSubSource = btn.dataset.subsource;
        updateSubSourceUI();

        if (currentSubSource === "site" && siteCues.length > 0) {
            activeCues = siteCues;
            subtitlesEnabled = true;
            subtitleBtn.classList.add("active");
        } else if (currentSubSource === "custom" && customCues.length > 0) {
            activeCues = customCues;
            subtitlesEnabled = true;
            subtitleBtn.classList.add("active");
        } else {
            subtitlesEnabled = false;
            subtitleBtn.classList.remove("active");
            subTextEl.style.visibility = "hidden";
            subTextEl.style.opacity = "0";
        }
        updateSubtitle();
    });
});

function bindPlayerButton(el, callback) {
    if (!el) return;
    let handledTouch = false;
    el.addEventListener("touchstart", (e) => {
        e.stopPropagation();
    }, { passive: true });
    el.addEventListener("touchend", (e) => {
        e.stopPropagation();
        e.preventDefault();
        handledTouch = true;
        setTimeout(() => { handledTouch = false; }, 350);
        callback(e);
    }, { passive: false });
    el.addEventListener("click", (e) => {
        e.stopPropagation();
        if (handledTouch) return;
        callback(e);
    });
}

bindPlayerButton(subtitleBtn, () => {
    subtitlesEnabled = !subtitlesEnabled;
    if (subtitlesEnabled) {
        subtitleBtn.classList.add("active");
        updateSubtitle();
    } else {
        subtitleBtn.classList.remove("active");
        subTextEl.style.visibility = "hidden";
        subTextEl.style.opacity = "0";
    }
});

bindPlayerButton(settingsBtn, () => {
    settingsMenu.classList.toggle("active");
    showPlayerControls();
});

const sizeSlider = document.getElementById("sizeSlider");
const sizeValue = document.getElementById("sizeValue");
sizeSlider.addEventListener("input", (e) => {
    const val = e.target.value + "px";
    root.style.setProperty("--sub-size", val);
    sizeValue.innerText = val;
    saveSubSettings();
});

document.getElementById("fontSelect").addEventListener("change", (e) => {
    root.style.setProperty("--sub-font", e.target.value);
    saveSubSettings();
});

document.getElementById("colorOptions").addEventListener("click", (e) => {
    if (e.target.classList.contains("opt-color")) {
        document.querySelectorAll("#colorOptions .opt-color").forEach(b => b.classList.remove("active"));
        e.target.classList.add("active");
        root.style.setProperty("--sub-color", e.target.dataset.color);
        saveSubSettings();
    }
});

document.getElementById("bgOptions").addEventListener("click", (e) => {
    if (e.target.classList.contains("opt-btn")) {
        document.querySelectorAll("#bgOptions .opt-btn").forEach(b => b.classList.remove("active"));
        e.target.classList.add("active");
        root.style.setProperty("--sub-bg", e.target.dataset.bg);
        saveSubSettings();
    }
});

document.getElementById("strokeToggle").addEventListener("change", (e) => {
    if (e.target.checked) root.style.setProperty("--sub-stroke", "2px 2px 4px #000, -2px -2px 4px #000, 2px -2px 4px #000, -2px 2px 4px #000");
    else root.style.setProperty("--sub-stroke", "none");
    saveSubSettings();
});

document.getElementById("posSlider").addEventListener("input", (e) => {
    subOverlay.style.bottom = e.target.value + "px";
    saveSubSettings();
});

function showPlayerControls() {
    if (isPlayerLocked) return;
    const playerTopBar = document.getElementById("playerTopBar");
    if (playerTopBar) playerTopBar.classList.remove("hidden-controls");
    playerControls.classList.remove("hidden-controls");
    centerPlayIcon.classList.remove("hidden-controls");
    clearTimeout(hideControlsTimeout);

    if (isPlaying && !settingsMenu.classList.contains("active")) {
        hideControlsTimeout = setTimeout(() => {
            if (playerTopBar) playerTopBar.classList.add("hidden-controls");
            playerControls.classList.add("hidden-controls");
            centerPlayIcon.classList.add("hidden-controls");
            settingsMenu.classList.remove("active");
        }, 3500);
    }
}

function hidePlayerControlsImmediate() {
    const playerTopBar = document.getElementById("playerTopBar");
    if (playerTopBar) playerTopBar.classList.add("hidden-controls");
    playerControls.classList.add("hidden-controls");
    centerPlayIcon.classList.add("hidden-controls");
    settingsMenu.classList.remove("active");
    clearTimeout(hideControlsTimeout);
}

function saveCurrentProgress() {
    try {
        if (currentPlayingEpId && realVideo && !isNaN(realVideo.duration) && realVideo.duration > 0) {
            const normEpId = String(currentPlayingEpId).replace(/^local_/, "");
            const sec = realVideo.currentTime || 0;
            const dur = realVideo.duration || 0;
            if (sec > 0) {
                try {
                    localStorage.setItem("slate_ep_progress_" + normEpId, String(sec));
                    if (dur > 0) {
                        localStorage.setItem("slate_ep_duration_" + normEpId, String(dur));
                        if (sec / dur >= 0.9) {
                            localStorage.setItem("slate_ep_completed_" + normEpId, "true");
                        }
                    }
                } catch(e) {}
            }
            let posterImg = "";
            if (typeof currentItem !== "undefined" && currentItem) {
                posterImg = (currentItem.style && currentItem.style.image) ? currentItem.style.image : (currentItem.image || "");
            }
            if (!posterImg && normEpId) {
                posterImg = localStorage.getItem("slate_ep_poster_" + normEpId) || localStorage.getItem("slate_download_poster_" + normEpId) || "";
            }
            if (!posterImg && window.downloadManager) {
                const dlItem = window.downloadManager.items.get(normEpId) || window.downloadManager.items.get(String(currentPlayingEpId));
                if (dlItem && dlItem.poster) posterImg = dlItem.poster;
            }
            if (!posterImg && currentItem && currentItem.id) {
                posterImg = localStorage.getItem("slate_show_poster_" + String(currentItem.id)) || "";
            }
            saveHistory({
                showId: (currentItem && currentItem.id) ? currentItem.id : normEpId,
                epId: normEpId,
                title: playerTitle.textContent || "فيديو",
                image: posterImg,
                currentTime: sec,
                duration: realVideo.duration || 0,
                type: (currentItem && currentItem.type) ? currentItem.type : "EPISODE",
                seasonId: currentPlayingSeasonId || null,
                seasonTitle: currentPlayingSeasonTitle || null
            });
            lastSaveTime = Date.now();
        }
    } catch (err) {
        console.warn("Could not save progress:", err);
    }
}

function closePlayer() {
    try {
        saveCurrentProgress();
    } catch (e) {}
    
    userPlaybackIntent = "STOPPED";
    isPlayerLocked = false;
    isDragging = false;
    isEngineDragging = false;
    isEngineSeeking = false;
    isSeeking = false;
    isGestureDrag = false;
    gestureType = null;
    isLongPress = false;
    unlockCooldownUntil = 0;

    clearTimeout(hideControlsTimeout);
    clearTimeout(gestureCapsuleTimer);
    clearTimeout(lockGestureTimer);
    clearTimeout(longPressTimer);
    if (typeof touchTimer !== "undefined" && touchTimer) {
        clearTimeout(touchTimer);
        touchTimer = null;
    }
    clearTimeout(engineSafetyTimer);

    if (playerLoader) playerLoader.style.display = "none";

    // 1. Hide and reset settings menu
    if (settingsMenu) {
        settingsMenu.classList.remove("active");
    }

    // 2. Hide and reset player gesture capsule
    const capsule = document.getElementById("playerGestureCapsule");
    if (capsule) {
        capsule.classList.add("hidden");
    }

    // 3. Hide and reset player lock overlay
    const lockOverlay = document.getElementById("playerLockOverlay");
    if (lockOverlay) {
        lockOverlay.classList.add("hidden");
    }
    const lockContainer = document.getElementById("animatedLockContainer");
    if (lockContainer) {
        lockContainer.classList.remove("animating-lock", "animating-unlock");
    }

    // 4. Reset player controls, top bar and center icon
    const playerTopBar = document.getElementById("playerTopBar");
    if (playerTopBar) playerTopBar.classList.remove("hidden-controls");
    if (playerControls) playerControls.classList.remove("hidden-controls");
    if (centerPlayIcon) centerPlayIcon.classList.remove("hidden-controls");

    // 5. Hide auxiliary indicators and skip buttons
    if (speedIndicator) speedIndicator.classList.remove("show");
    if (skipSegmentBtn) skipSegmentBtn.classList.add("hidden");
    if (skipLeft) skipLeft.classList.remove("show");
    if (skipRight) skipRight.classList.remove("show");

    if (window.AndroidNative) {
        try {
            if (typeof window.AndroidNative.setScreenOrientation === 'function') {
                window.AndroidNative.setScreenOrientation(false);
            }
            if (typeof window.AndroidNative.setFullscreen === 'function') {
                window.AndroidNative.setFullscreen(false);
            }
        } catch (e) {}
    }

    playerScreen.classList.remove("active", "force-rotate");
    try {
        realVideo.pause();
        realVideo.removeAttribute("src");
        realVideo.load();
    } catch (e) {}

    if (subTextEl) {
        subTextEl.style.visibility = "hidden";
        subTextEl.style.opacity = "0";
        subTextEl.innerHTML = "";
    }
    siteCues = [];
    customCues = [];
    activeCues = [];
    subtitlesEnabled = false;
    if (subtitleBtn) subtitleBtn.classList.remove("active");
    currentPlayingEpId = null;

    if (document.fullscreenElement) {
        try {
            document.exitFullscreen().catch(() => {});
        } catch (e) {}
    }

    try {
        updateEpisodesListProgress();
    } catch (e) {}
}

bindPlayerButton(document.getElementById("closePlayerBtn"), () => {
    if (isPlayerLocked) return;
    closePlayer();
});

function togglePlayPause() {
    if (isPlayerLocked) return;
    if (!realVideo.src) return;
    if (userPlaybackIntent === "PLAYING" && !realVideo.paused) {
        safePause();
    } else {
        safePlay();
    }
}

function toggleFullscreen() {
    if (isPlayerLocked) return;
    if (window.AndroidNative) {
        if (typeof window.AndroidNative.setScreenOrientation === 'function') {
            window.AndroidNative.setScreenOrientation(true);
        }
        if (typeof window.AndroidNative.setFullscreen === 'function') {
            window.AndroidNative.setFullscreen(true);
        }
    }

    if (!document.fullscreenElement) {
        if (playerScreen.requestFullscreen) playerScreen.requestFullscreen().catch(e => e);
        else if (playerScreen.webkitRequestFullscreen) playerScreen.webkitRequestFullscreen();
    } else {
        if (document.exitFullscreen) document.exitFullscreen();
        else if (document.webkitExitFullscreen) document.webkitExitFullscreen();
    }
    playerScreen.classList.toggle("force-rotate");
    if (screen.orientation && screen.orientation.lock) screen.orientation.lock("landscape").catch(e => e);
}

const fsBtn = document.getElementById("fullscreenBtn");
if (fsBtn) {
    fsBtn.addEventListener("click", (e) => {
        e.stopPropagation();
        toggleFullscreen();
    });
}

realVideo.addEventListener("play", () => {
    userPlaybackIntent = "PLAYING";
    updatePlayPauseUI(true);
    showPlayerControls();
    playerLoader.style.display = "none";
});

realVideo.addEventListener("pause", () => {
    if (isEngineSeeking || isEngineDragging || isDragging) return;
    if (userPlaybackIntent === "PLAYING") {
        setTimeout(() => {
            if (userPlaybackIntent === "PLAYING" && realVideo.paused && !isEngineSeeking && !isDragging && !isEngineDragging) {
                safePlay();
            }
        }, 200);
        return;
    }
    updatePlayPauseUI(false);
    showPlayerControls();
    if (playerLoader) playerLoader.style.display = "none";
    saveCurrentProgress();
});

realVideo.addEventListener("seeking", () => {
    isEngineSeeking = true;
    isSeeking = true;
    if (playerLoader) playerLoader.style.display = "block";
});

realVideo.addEventListener("seeked", () => {
    isEngineSeeking = false;
    isSeeking = false;
    clearTimeout(seekSafetyWatchdog);
    clearTimeout(engineSafetyTimer);
    if (playerLoader) playerLoader.style.display = "none";
    if (userPlaybackIntent === "PLAYING" && realVideo.paused && !isDragging && !isEngineDragging) {
        safePlay();
    }
});

realVideo.addEventListener("waiting", () => {
    if (!isDragging && !isEngineDragging) {
        if (playerLoader) playerLoader.style.display = "block";
    }
});

realVideo.addEventListener("stalled", () => {
    if (userPlaybackIntent === "PLAYING" && realVideo.paused && !isEngineSeeking && !isDragging && !isEngineDragging) {
        safePlay();
    }
});

realVideo.addEventListener("playing", () => {
    isEngineSeeking = false;
    isSeeking = false;
    clearTimeout(seekSafetyWatchdog);
    clearTimeout(engineSafetyTimer);
    userPlaybackIntent = "PLAYING";
    updatePlayPauseUI(true);
    if (playerLoader) playerLoader.style.display = "none";
});

realVideo.addEventListener("canplaythrough", () => {
    if (playerLoader) playerLoader.style.display = "none";
});

realVideo.addEventListener("canplay", () => {
    if (playerLoader) playerLoader.style.display = "none";
    if (userPlaybackIntent === "PLAYING" && realVideo.paused && !isDragging && !isEngineDragging && !isEngineSeeking) {
        safePlay();
    }
    renderMarkers();
});

realVideo.addEventListener("timeupdate", () => {
    if (playerLoader && playerLoader.style.display === "block" && !isDragging && !isEngineDragging) {
        playerLoader.style.display = "none";
    }
    if (isDragging || isEngineDragging) return;
    currentTime = realVideo.currentTime;
    updatePlayerUI();
    updateSubtitle();
    checkAutoSkip();

    if (progressMarkers.children.length === 0 && realVideo.duration > 0 && 
        (videoMarkers.intro || videoMarkers.outro || (videoMarkers.cuts && videoMarkers.cuts.length > 0))) {
        renderMarkers();
    }

    if (Date.now() - lastSaveTime > 5000 && currentPlayingEpId && !isNaN(realVideo.duration) && realVideo.duration > 0) {
        saveCurrentProgress();
    }
});

realVideo.addEventListener("loadedmetadata", () => {
    duration = realVideo.duration;
    durationTimeText.textContent = formatTime(duration);
    updatePlayerUI();
});

realVideo.addEventListener("ended", () => {
    userPlaybackIntent = "STOPPED";
    updatePlayPauseUI(false);
    playerLoader.style.display = "none";
    if (currentPlayingEpId) {
        const normEpId = String(currentPlayingEpId).replace(/^local_/, "");
        try {
            localStorage.setItem("slate_ep_completed_" + normEpId, "true");
            if (realVideo.duration > 0) {
                localStorage.setItem("slate_ep_progress_" + normEpId, String(realVideo.duration));
                localStorage.setItem("slate_ep_duration_" + normEpId, String(realVideo.duration));
            }
        } catch(e) {}
    }
    saveCurrentProgress();
    try {
        updateEpisodesListProgress();
    } catch(e) {}
});

realVideo.addEventListener("error", (e) => {
    playerLoader.style.display = "none";
    const err = realVideo.error;
    const errCode = err ? err.code : "unknown";
    const errMsg = err ? err.message : "";
    console.error("[Diagnostic realVideo error] code:", errCode, "message:", errMsg, "url:", currentVideoUrl);

    let errorDesc = "تعذر تشغيل الفيديو";
    if (errCode === 1) errorDesc = "تم إيقاف تشغيل الفيديو";
    else if (errCode === 2) errorDesc = "خطأ في الشبكة أثناء تحميل الفيديو";
    else if (errCode === 3) errorDesc = "تعذر فك ترميز الفيديو في المشغل";
    else if (errCode === 4) errorDesc = "صيغة الفيديو أو الرابط غير مدعوم في المتصفح";

    // Strictly keep playback in-app per user requirement; do not launch external players
    if (availableVideos && availableVideos.length > 1) {
        const remaining = availableVideos.filter(v => v.url && v.url !== currentVideoUrl);
        if (remaining.length > 0) {
            console.log("[Player] Switching to fallback quality in in-app player:", remaining[0]);
            showToast("جاري التبديل لجودة بديلة...");
            const targetBtn = [...qualityOptions.children].find(b => b.textContent.includes(String(remaining[0].quality)));
            changeQuality(remaining[0].url, targetBtn || qualityOptions.firstElementChild);
            return;
        }
    }

    showToast(`${errorDesc} (رمز الخطأ: ${errCode})`);
});

function formatTime(sec) {
    if (isNaN(sec)) return "0:00";
    const h = Math.floor(sec / 3600);
    const m = Math.floor((sec % 3600) / 60);
    const s = Math.floor(sec % 60);
    if (h > 0) return h + ":" + (m < 10 ? "0" + m : m) + ":" + (s < 10 ? "0" + s : s);
    return m + ":" + (s < 10 ? "0" + s : s);
}

function updatePlayerUI() {
    const dur = (duration && !isNaN(duration) && duration > 0) ? duration : (realVideo.duration || 0);
    if (!dur || isNaN(dur) || dur <= 0) return;
    const safeCurrent = (!isNaN(currentTime) && isFinite(currentTime)) ? currentTime : 0;
    const percent = Math.max(0, Math.min(100, (safeCurrent / dur) * 100));
    progressFill.style.width = percent + "%";
    progressThumb.style.left = percent + "%";
    currentTimeText.textContent = formatTime(safeCurrent);
    durationTimeText.textContent = formatTime(dur);
}

function showSkipIndicator(element) {
    element.classList.add("show");
    setTimeout(() => element.classList.remove("show"), 600);
}

function skipTime(seconds) {
    if (!realVideo.src) return;
    if (isPlayerLocked || Date.now() < unlockCooldownUntil) return;
    
    try {
        realVideo.playbackRate = 1.0;
        if (speedIndicator) speedIndicator.classList.remove("show");
    } catch(e) {}
    
    const maxDuration = (duration && !isNaN(duration) && duration > 0) ? duration : (realVideo.duration || 0);
    const baseTime = (pendingSeekTarget !== null) ? pendingSeekTarget : realVideo.currentTime;
    const targetTime = Math.max(0, Math.min(maxDuration, baseTime + seconds));
    pendingSeekTarget = targetTime;

    currentTime = targetTime;
    updatePlayerUI();
    
    if (seconds > 0) showSkipIndicator(skipRight);
    else showSkipIndicator(skipLeft);
    showPlayerControls();

    clearTimeout(seekDebounceTimer);
    seekDebounceTimer = setTimeout(() => {
        const finalTarget = pendingSeekTarget;
        pendingSeekTarget = null;
        if (finalTarget !== null) {
            executeSeek(finalTarget, true);
        }
    }, 100);
}

bindPlayerButton(playPauseBtn, () => togglePlayPause());
bindPlayerButton(centerPlayIcon, () => togglePlayPause());
bindPlayerButton(document.getElementById("rewindBtn"), () => { 
    if (isPlayerLocked || Date.now() < unlockCooldownUntil) return;
    skipTime(-10); 
});
bindPlayerButton(document.getElementById("forwardBtn"), () => { 
    if (isPlayerLocked || Date.now() < unlockCooldownUntil) return;
    skipTime(10); 
});

let spaceHoldTimer = null;
let isSpaceSpeeding = false;
let originalPlaybackRate = 1;

document.addEventListener("keydown", (e) => {
    if (!playerScreen.classList.contains("active")) return;

    if (e.key === "f" || e.key === "F") {
        e.preventDefault();
        toggleFullscreen();
    }

    if (e.key === " " && !e.repeat) {
        e.preventDefault();
        isSpaceSpeeding = false;

        spaceHoldTimer = setTimeout(() => {
            isSpaceSpeeding = true;
            originalPlaybackRate = realVideo.playbackRate;
            realVideo.playbackRate = 2.0;
            speedIndicator.classList.add("show");
        }, 250);
    }

    if (e.key === "ArrowRight" && !e.repeat) { e.preventDefault(); skipTime(10); }
    if (e.key === "ArrowLeft" && !e.repeat) { e.preventDefault(); skipTime(-10); }
});

document.addEventListener("keyup", (e) => {
    if (!playerScreen.classList.contains("active")) return;

    if (e.key === " ") {
        e.preventDefault();
        if (spaceHoldTimer) {
            clearTimeout(spaceHoldTimer);
            spaceHoldTimer = null;
        }

        if (isSpaceSpeeding) {
            realVideo.playbackRate = originalPlaybackRate;
            isSpaceSpeeding = false;
            speedIndicator.classList.remove("show");
        } else {
            togglePlayPause();
        }
    }
});

playerVideoArea.addEventListener("contextmenu", e => e.preventDefault());

let touchTimer = null;
let isTouchDevice = false;
let longPressTimer = null;
let isLongPress = false;
let lastTouchTime = 0;
let uiWasToggled = false;

function isInteractiveElement(target) {
    if (isPlayerLocked) return false;
    if (!target) return false;
    const el = target.nodeType === 3 ? target.parentElement : target;
    if (!el || !el.closest) return false;
    return !!el.closest("button, .player-btn, .play-pause-btn, .player-center-btn, .player-center-controls, .player-controls, .player-top-bar, .player-buttons, .progress-bar-container, #progressBar, .progress-fill, .progress-thumb, .settings-menu, .skip-segment-btn, .player-center-icon, .player-title, .time-text, .opt-color, .opt-btn, input, select, label, .upload-btn");
}

let gestureStartX = 0;
let gestureStartY = 0;
let isGestureDrag = false;
let gestureType = "";
let gestureInitialValue = 0;
let gestureCapsuleTimer = null;

function showGestureCapsule(type, value) {
    const capsule = document.getElementById("playerGestureCapsule");
    const iconSpan = document.getElementById("capsuleIcon");
    const barFill = document.getElementById("capsuleBarFill");
    const percentSpan = document.getElementById("capsulePercent");
    
    if (!capsule || !barFill || !percentSpan) return;
    
    const clamped = Math.max(0, Math.min(100, Math.round(value)));
    
    if (iconSpan) {
        if (type === "volume") {
            if (clamped === 0) {
                iconSpan.innerHTML = '<svg viewBox="0 0 24 24"><path d="M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z"/></svg>';
            } else if (clamped < 45) {
                iconSpan.innerHTML = '<svg viewBox="0 0 24 24"><path d="M7 9v6h4l5 5V4l-5 5H7zm11.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02z"/></svg>';
            } else {
                iconSpan.innerHTML = '<svg viewBox="0 0 24 24"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/></svg>';
            }
        } else {
            iconSpan.innerHTML = '<svg viewBox="0 0 24 24"><path d="M20 15.31L23.31 12 20 8.69V4h-4.69L12 .69 8.69 4H4v4.69L.69 12 4 15.31V20h4.69L12 23.31 15.31 20H20v-4.69zM12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6 6 2.69 6 6-2.69 6-6 6z"/></svg>';
        }
    }

    barFill.style.width = clamped + "%";
    percentSpan.textContent = clamped + "%";
    
    capsule.classList.remove("hidden");
    
    if (gestureCapsuleTimer) clearTimeout(gestureCapsuleTimer);
    gestureCapsuleTimer = setTimeout(() => {
        capsule.classList.add("hidden");
    }, 1500);
}

let isPlayerLocked = false;
let unlockCooldownUntil = 0;
let lockGestureTimer = null;
let lockGestureReady = false;
let lockGestureStartY = 0;

function togglePlayerLock() {
    isPlayerLocked = !isPlayerLocked;
    
    const lockOverlay = document.getElementById("playerLockOverlay");
    const lockContainer = document.getElementById("animatedLockContainer");
    
    if (!lockOverlay || !lockContainer) return;
    
    lockContainer.classList.remove("animating-lock", "animating-unlock");
    void lockContainer.offsetWidth;
    
    if (isPlayerLocked) {
        hidePlayerControlsImmediate();
        lockContainer.classList.add("animating-lock");
        
        if (window.AndroidNative && window.AndroidNative.showToast) {
            window.AndroidNative.showToast("تم قفل شاشة المشغل");
        } else if (typeof showToast === "function") {
            showToast("تم قفل شاشة المشغل");
        }
    } else {
        unlockCooldownUntil = Date.now() + 2000;
        lockContainer.classList.add("animating-unlock");
        
        if (window.AndroidNative && window.AndroidNative.showToast) {
            window.AndroidNative.showToast("تم فك القفل (حماية من التقديم لمدة ثانيتين)");
        } else if (typeof showToast === "function") {
            showToast("تم فك قفل المشغل");
        }
        
        showPlayerControls();
    }
    
    lockOverlay.classList.remove("hidden");
    setTimeout(() => {
        lockOverlay.classList.add("hidden");
    }, 1800);
}

playerVideoArea.addEventListener("touchstart", (e) => {
    if (!playerScreen.classList.contains("active")) return;
    isTouchDevice = true;
    lockGestureReady = false;
    if (lockGestureTimer) {
        clearTimeout(lockGestureTimer);
        lockGestureTimer = null;
    }

    if (e.touches.length >= 2) {
        if (longPressTimer) {
            clearTimeout(longPressTimer);
            longPressTimer = null;
        }
        if (isLongPress) {
            realVideo.playbackRate = originalPlaybackRate || 1.0;
            isLongPress = false;
            speedIndicator.classList.remove("show");
        }
        if (touchTimer) {
            clearTimeout(touchTimer);
            touchTimer = null;
        }
        isGestureDrag = false;
        gestureType = null;
        if (gestureCapsuleTimer) clearTimeout(gestureCapsuleTimer);
        const capsule = document.getElementById("playerGestureCapsule");
        if (capsule) capsule.classList.add("hidden");

        const isControlsHidden = playerControls.classList.contains("hidden-controls");
        const isMoviePlaying = !realVideo.paused;
        
        if (isPlayerLocked || (isMoviePlaying && isControlsHidden)) {
            lockGestureStartY = (e.touches[0].clientY + e.touches[1].clientY) / 2;
            lockGestureTimer = setTimeout(() => {
                lockGestureReady = true;
            }, 400);
            return;
        }
    }

    if (isPlayerLocked || Date.now() < unlockCooldownUntil) {
        if (longPressTimer) {
            clearTimeout(longPressTimer);
            longPressTimer = null;
        }
        if (isLongPress) {
            realVideo.playbackRate = originalPlaybackRate || 1.0;
            isLongPress = false;
            speedIndicator.classList.remove("show");
        }
        e.preventDefault();
        return;
    }

    if (isInteractiveElement(e.target)) return;

    if (touchTimer) clearTimeout(touchTimer);

    const t = e.touches[0];
    gestureStartX = t.clientX;
    gestureStartY = t.clientY;
    isGestureDrag = false;

    const rect = playerVideoArea.getBoundingClientRect();
    const touchX = gestureStartX - rect.left;
    if (touchX <= rect.width * 0.28) {
        gestureType = "volume";
        if (window.AndroidNative && window.AndroidNative.getSystemVolume) {
            gestureInitialValue = window.AndroidNative.getSystemVolume();
        } else {
            gestureInitialValue = Math.round(realVideo.volume * 100);
        }
    } else if (touchX >= rect.width * 0.72) {
        gestureType = "brightness";
        if (window.AndroidNative && window.AndroidNative.getSystemBrightness) {
            gestureInitialValue = Math.round(window.AndroidNative.getSystemBrightness() * 100);
        } else {
            gestureInitialValue = window.localBrightnessFallback || 50;
        }
    } else {
        gestureType = null;
    }
}, { passive: false });

playerVideoArea.addEventListener("touchmove", (e) => {
    if (!playerScreen.classList.contains("active")) return;
    if (e.touches.length === 2 && (lockGestureReady || lockGestureTimer)) {
        const currentY = (e.touches[0].clientY + e.touches[1].clientY) / 2;
        const dy = currentY - lockGestureStartY;
        
        if (lockGestureReady && dy > 40) {
            togglePlayerLock();
            lockGestureReady = false;
            if (lockGestureTimer) {
                clearTimeout(lockGestureTimer);
                lockGestureTimer = null;
            }
        }
        e.preventDefault();
        return;
    }

    if (isPlayerLocked || Date.now() < unlockCooldownUntil) {
        e.preventDefault();
        return;
    }

    if (isInteractiveElement(e.target)) return;

    const t = e.touches[0];
    const currentX = t.clientX;
    const currentY = t.clientY;
    const dx = currentX - gestureStartX;
    const dy = currentY - gestureStartY;

    if (!isGestureDrag && gestureType !== null) {
        if (Math.abs(dy) > 15 && Math.abs(dy) > Math.abs(dx)) {
            isGestureDrag = true;
        }
    }

    if (isGestureDrag && gestureType !== null) {
        const rect = playerVideoArea.getBoundingClientRect();
        const change = -Math.round((dy / (rect.height * 0.5)) * 100);
        let newValue = gestureInitialValue + change;
        newValue = Math.max(0, Math.min(newValue, 100));

        if (gestureType === "volume") {
            if (window.AndroidNative && window.AndroidNative.setSystemVolume) {
                window.AndroidNative.setSystemVolume(newValue);
            }
            realVideo.volume = newValue / 100;
        } else if (gestureType === "brightness") {
            if (window.AndroidNative && window.AndroidNative.setSystemBrightness) {
                window.AndroidNative.setSystemBrightness(newValue / 100);
            }
            window.localBrightnessFallback = newValue;
        }

        showGestureCapsule(gestureType, newValue);
    }
}, { passive: false });

playerVideoArea.addEventListener("touchend", (e) => {
    if (!playerScreen.classList.contains("active")) return;
    if (lockGestureTimer) {
        clearTimeout(lockGestureTimer);
        lockGestureTimer = null;
    }
    lockGestureReady = false;

    if (isPlayerLocked || Date.now() < unlockCooldownUntil) {
        if (touchTimer) {
            clearTimeout(touchTimer);
            touchTimer = null;
        }
        isGestureDrag = false;
        gestureType = null;
        lastTouchTime = 0;
        e.preventDefault();
        return;
    }

    const touchPoint = (e.changedTouches && e.changedTouches[0]) ? e.changedTouches[0] : null;
    const hitEl = touchPoint ? document.elementFromPoint(touchPoint.clientX, touchPoint.clientY) : null;
    if (isInteractiveElement(e.target) || (hitEl && isInteractiveElement(hitEl))) return;

    if (isGestureDrag) {
        isGestureDrag = false;
        gestureType = null;
        return;
    }

    const now = Date.now();
    if (now - lastTouchTime < 300) {
        clearTimeout(touchTimer);
        touchTimer = null;
        const rect = playerVideoArea.getBoundingClientRect();
        const x = e.changedTouches[0].clientX - rect.left;
        if (x < rect.width / 2) skipTime(-10);
        else skipTime(10);
        
        if (uiWasToggled) {
            if (playerControls.classList.contains("hidden-controls")) showPlayerControls();
            else hidePlayerControlsImmediate();
        }
    } else {
        uiWasToggled = true;
        if (playerControls.classList.contains("hidden-controls")) showPlayerControls();
        else hidePlayerControlsImmediate();
        
        touchTimer = setTimeout(() => {
            uiWasToggled = false;
            touchTimer = null;
        }, 300);
    }
    lastTouchTime = now;
});

playerVideoArea.addEventListener("touchcancel", (e) => {
    if (!playerScreen.classList.contains("active")) return;
    if (lockGestureTimer) {
        clearTimeout(lockGestureTimer);
        lockGestureTimer = null;
    }
    lockGestureReady = false;
    isGestureDrag = false;
    gestureType = null;
});

let mouseTapTimer = null;
let isMouseDoubleClick = false;

playerVideoArea.addEventListener("mousedown", (e) => {
    if (!playerScreen.classList.contains("active")) return;
    if (isPlayerLocked) {
        e.preventDefault();
        return;
    }
    if (isTouchDevice) return;
    if (isInteractiveElement(e.target)) return;
    if (mouseTapTimer) clearTimeout(mouseTapTimer);
});

playerVideoArea.addEventListener("mouseup", (e) => {
    if (!playerScreen.classList.contains("active")) return;
    if (isPlayerLocked) {
        e.preventDefault();
        return;
    }
    if (isTouchDevice) return;
    if (isInteractiveElement(e.target)) return;

    if (mouseTapTimer) {
        clearTimeout(mouseTapTimer);
        mouseTapTimer = null;
        isMouseDoubleClick = true;
        const rect = playerVideoArea.getBoundingClientRect();
        const x = e.clientX - rect.left;
        if (x < rect.width / 2) skipTime(-10);
        else skipTime(10);
    } else {
        isMouseDoubleClick = false;
        mouseTapTimer = setTimeout(() => {
            if (!isMouseDoubleClick) {
                if (playerControls.classList.contains("hidden-controls")) showPlayerControls();
                else hidePlayerControlsImmediate();
            }
            mouseTapTimer = null;
        }, 250);
    }
});

let dragTargetTime = 0;
const progressBarContainer = document.querySelector(".progress-bar-container");

function getEventX(e) {
    if (e.touches && e.touches.length > 0) return e.touches[0].clientX;
    if (e.changedTouches && e.changedTouches.length > 0) return e.changedTouches[0].clientX;
    return e.clientX || 0;
}

let wasPlayingBeforeDrag = false;

function handleProgressDragStart(e) {
    if (isPlayerLocked || Date.now() < unlockCooldownUntil) return;
    const dur = (duration && !isNaN(duration) && duration > 0) ? duration : (realVideo.duration || 0);
    if (!dur || isNaN(dur) || dur <= 0) return;

    wasPlayingBeforeDrag = (userPlaybackIntent === "PLAYING") || !realVideo.paused;
    isDragging = true;
    isEngineDragging = true;
    handleProgressDragMove(e);
    showPlayerControls();
}

function handleProgressDragMove(e) {
    if (!isDragging) return;
    const dur = (duration && !isNaN(duration) && duration > 0) ? duration : (realVideo.duration || 0);
    if (!dur || isNaN(dur) || dur <= 0) return;

    const rect = progressBar.getBoundingClientRect();
    if (!rect || rect.width <= 0) return;
    const clientX = getEventX(e);
    let clickX = clientX - rect.left;
    clickX = Math.max(0, Math.min(clickX, rect.width));

    dragTargetTime = dur * (clickX / rect.width);
    currentTime = dragTargetTime;

    const percent = Math.max(0, Math.min(100, (currentTime / dur) * 100));
    progressFill.style.width = percent + "%";
    progressThumb.style.left = percent + "%";
    currentTimeText.textContent = formatTime(currentTime);
}

function handleProgressDragEnd(e) {
    if (!isDragging) return;
    isDragging = false;
    isEngineDragging = false;

    const dur = (duration && !isNaN(duration) && duration > 0) ? duration : (realVideo.duration || 0);
    if (dur && !isNaN(dragTargetTime) && isFinite(dragTargetTime)) {
        pendingSeekTarget = null;
        executeSeek(dragTargetTime, wasPlayingBeforeDrag);
    }
    showPlayerControls();
}

if (progressBarContainer) {
    progressBarContainer.addEventListener("mousedown", (e) => {
        e.stopPropagation();
        handleProgressDragStart(e);
    });
    progressBarContainer.addEventListener("touchstart", (e) => {
        e.stopPropagation();
        handleProgressDragStart(e);
    }, { passive: false });
}

document.addEventListener("mousemove", (e) => {
    if (isDragging) {
        handleProgressDragMove(e);
    }
});

document.addEventListener("touchmove", (e) => {
    if (isDragging) {
        if (e.cancelable) e.preventDefault();
        handleProgressDragMove(e);
    }
}, { passive: false });

document.addEventListener("mouseup", (e) => {
    if (isDragging) {
        handleProgressDragEnd(e);
    }
});

document.addEventListener("touchend", (e) => {
    if (isDragging) {
        handleProgressDragEnd(e);
    }
});

document.addEventListener("touchcancel", (e) => {
    if (isDragging) {
        handleProgressDragEnd(e);
    }
});

let startY = 0, currentTranslate = 0, isRubberBanding = false, rafIdRubber = null, cachedScrollHeight = 0, cachedClientHeight = 0;
let animationId = null;

function setTranslateY(val) {
    if (rafIdRubber) cancelAnimationFrame(rafIdRubber);
    rafIdRubber = requestAnimationFrame(() => { scrollInner.style.transform = "translateY(" + val + "px)"; rafIdRubber = null; });
}

function animateSpring(from, to) {
    if (animationId) cancelAnimationFrame(animationId);
    const start = performance.now(), duration = 800;

    function frame(now) {
        const t = Math.min((now - start) / duration, 1);
        const decay = Math.exp(-4 * t), oscillation = Math.cos(t * Math.PI * 3.5);
        const val = to + (from - to) * decay * oscillation;
        setTranslateY(val);
        if (t < 1) animationId = requestAnimationFrame(frame);
        else { setTranslateY(0); currentTranslate = 0; animationId = null; }
    }
    animationId = requestAnimationFrame(frame);
}

// Native smooth scrolling: Android hardware compositor handles inertial scrolling directly
searchResults.style.webkitOverflowScrolling = "touch";
searchResults.style.overscrollBehavior = "contain";

document.addEventListener("click", function(e) {
    if (!e.target.closest(".search-wrapper") && !e.target.closest("#details-screen") && !e.target.closest("#player-screen") && !e.target.closest(".modal-overlay") && !e.target.closest(".search-menu-btn") && !e.target.closest("#episodes-screen") && !e.target.closest("#list-screen") && !e.target.closest(".main-shortcuts")) {
        searchResults.classList.remove("active");
    }
    if (!e.target.closest(".settings-menu") && !e.target.closest("#settingsBtn")) {
        settingsMenu.classList.remove("active");
    }
});

loadPerfMode();
loadCustomFont();
loadSubSettings();

class DownloadManager {
    constructor() {
        this.items = new Map();
        this.actionLocks = new Map();
        this.seriesLocks = new Set();
        this.MIN_ACTION_INTERVAL = 800;
        this.currentTab = "active";
        this.updateInterval = 400;
        this.pendingUpdates = new Set();
        this.throttleTimer = null;
        this.expandedSeries = new Set();
        this.collapsedSeries = new Set();
        this.updateListeners = new Set();
        this.isQueueProcessing = false;
        this.activeQueueEpId = null;
    }

    addUpdateListener(fn) {
        this.updateListeners.add(fn);
    }

    removeUpdateListener(fn) {
        this.updateListeners.delete(fn);
    }

    notifyUpdateListeners(item) {
        this.updateListeners.forEach(fn => {
            try { fn(item); } catch (e) {}
        });
    }

    async processQueue() {
        if (this.isQueueProcessing) return;
        this.isQueueProcessing = true;
        try {
            while (true) {
                const allItems = Array.from(this.items.values());

                // Check if any item is actively downloading
                const activeDownloading = allItems.find(item => item.status === "downloading");
                if (activeDownloading) {
                    this.activeQueueEpId = activeDownloading.id;
                    await this.waitForCompletion(activeDownloading.id);
                    continue;
                }

                // Find queued items
                const queuedItems = allItems.filter(item => item.status === "queued");
                if (queuedItems.length === 0) {
                    this.activeQueueEpId = null;
                    break;
                }

                // Sort queued items: prioritize by season and episode, then creation order
                queuedItems.sort((a, b) => {
                    const seA = this.parseSeasonEp(a);
                    const seB = this.parseSeasonEp(b);
                    if (seA.seasonNum !== seB.seasonNum) return seA.seasonNum - seB.seasonNum;
                    if (seA.epNum !== seB.epNum) return seA.epNum - seB.epNum;
                    return (a.createdAt || 0) - (b.createdAt || 0);
                });

                const nextItem = queuedItems[0];
                const freshNext = this.items.get(nextItem.id);
                if (!freshNext || freshNext.status !== "queued") {
                    continue;
                }

                this.activeQueueEpId = nextItem.id;
                await this.startQueuedItemDownload(nextItem);
            }
        } finally {
            this.isQueueProcessing = false;
            this.activeQueueEpId = null;
        }
    }

    async startQueuedItemDownload(item) {
        if (!item || !item.id) return;
        const fresh = this.items.get(item.id);
        if (!fresh || fresh.status !== "queued") return;

        fresh.status = "downloading";
        this.updateSingleItemDOM(fresh);
        this.notifyUpdateListeners(fresh);

        try {
            let videoUrl = fresh.url;
            let subUrl = fresh.subUrl || "";
            let videoMarkers = null;

            if (!videoUrl) {
                const data = await fetchEpisodeDataWithRetry(fresh.id);
                const cur = this.items.get(fresh.id);
                if (!cur || cur.status !== "downloading") {
                    // Was paused or cancelled while network request was pending
                    return;
                }

                if (data && data.videos && data.videos.length > 0) {
                    videoMarkers = extractMarkers(data);
                    helperSaveMarkers(fresh.id, videoMarkers);

                    const targetQual = (fresh.quality || "720p").replace(/p$/i, "");
                    let chosenVideo = data.videos.find(v => String(v.quality) === targetQual);
                    if (!chosenVideo) {
                        chosenVideo = data.videos.find(v => String(v.quality) === "720") || data.videos[0];
                    }

                    videoUrl = chosenVideo.url || "";
                    if (videoUrl && !videoUrl.startsWith("http://") && !videoUrl.startsWith("https://")) {
                        videoUrl = "https://cinema.albox.co" + (videoUrl.startsWith("/") ? "" : "/") + videoUrl;
                    }
                    fresh.url = videoUrl;

                    if (data.subtitles && data.subtitles.length > 0 && data.subtitles[0].vtt) {
                        subUrl = data.subtitles[0].vtt;
                        fresh.subUrl = subUrl;
                    }

                    if (!fresh.poster) {
                        const p = (data.poster || (data.item && data.item.image) || "");
                        if (p) fresh.poster = p;
                    }
                } else {
                    fresh.status = "failed";
                    this.updateSingleItemDOM(fresh);
                    this.notifyUpdateListeners(fresh);
                    showToast(`تعذر جلب رابط: ${fresh.title}`);
                    return;
                }
            }

            if (window.AndroidNative && window.AndroidNative.startDownloadWithQuality) {
                window.AndroidNative.startDownloadWithQuality(
                    String(fresh.id),
                    String(videoUrl),
                    String(fresh.title),
                    String(fresh.folder || "Series"),
                    String(fresh.filename || (fresh.id + ".mp4")),
                    String(subUrl || ""),
                    String(fresh.quality || "1080p"),
                    0,
                    String(fresh.poster || ""),
                    JSON.stringify(videoMarkers || { intro: null, outro: null, cuts: [] })
                );
            } else if (window.AndroidNative && window.AndroidNative.startDownload) {
                window.AndroidNative.startDownload(
                    String(fresh.id),
                    String(videoUrl),
                    String(fresh.title),
                    String(fresh.folder || "Series"),
                    String(fresh.filename || (fresh.id + ".mp4")),
                    String(subUrl || "")
                );
            }

            await this.waitForCompletion(fresh.id);
        } catch (err) {
            console.error("Error downloading queued episode", fresh.id, err);
            const cur = this.items.get(fresh.id);
            if (cur && cur.status === "downloading") {
                cur.status = "failed";
                this.updateSingleItemDOM(cur);
                this.notifyUpdateListeners(cur);
            }
        }
    }

    waitForDownloadCompletion(id, timeoutMs = 1800000) {
        return new Promise((resolve) => {
            const checkItem = () => {
                const item = this.items.get(id);
                if (!item) return false;
                if (item.status === "completed" || item.status === "failed") {
                    return true;
                }
                return false;
            };

            if (checkItem()) {
                resolve();
                return;
            }

            let timer = null;
            let timeoutTimer = null;

            const updateHandler = (item) => {
                if (String(item.id) === String(id)) {
                    if (item.status === "completed" || item.status === "failed") {
                        cleanup();
                        resolve();
                    }
                }
            };

            const cleanup = () => {
                if (timer) clearInterval(timer);
                if (timeoutTimer) clearTimeout(timeoutTimer);
                this.removeUpdateListener(updateHandler);
            };

            this.addUpdateListener(updateHandler);

            timer = setInterval(() => {
                if (checkItem()) {
                    cleanup();
                    resolve();
                }
            }, 1200);

            timeoutTimer = setTimeout(() => {
                cleanup();
                resolve();
            }, timeoutMs);
        });
    }

    isActionLocked(actionKey) {
        const now = Date.now();
        const last = this.actionLocks.get(actionKey) || 0;
        if (now - last < this.MIN_ACTION_INTERVAL) {
            return true;
        }
        this.actionLocks.set(actionKey, now);
        return false;
    }

    sanitize(str) {
        if (!str) return "video";
        return String(str)
            .replace(/[\/\\?%*:|"<>~#&]/g, "-")
            .replace(/\s+/g, " ")
            .trim()
            .substring(0, 80);
    }

    parseSeasonEp(item) {
        let seasonNum = 1;
        let epNum = 1;
        if (item.folder) {
            const f = item.folder.replace(/\\/g, "/");
            const parts = f.split("/").filter(Boolean);
            for (let i = parts.length - 1; i >= 0; i--) {
                const p = parts[i].trim();
                if (/^\d+$/.test(p)) {
                    seasonNum = parseInt(p, 10);
                    break;
                }
                const sMatch = p.match(/(?:الموسم|Season|S)\s*(\d+)/i);
                if (sMatch) {
                    seasonNum = parseInt(sMatch[1], 10);
                    break;
                }
            }
        }
        const sTitleMatch = (item.title || "").match(/(?:الموسم|Season|S)\s*(\d+)/i);
        if (sTitleMatch) {
            seasonNum = parseInt(sTitleMatch[1], 10);
        }

        const rawFilename = (item.filename || "").replace(/\.[^/.]+$/, "").replace(/ز/g, ".").trim();
        if (/^\d+$/.test(rawFilename)) {
            epNum = parseInt(rawFilename, 10);
        } else {
            const eMatch = (item.title || "").match(/(?:الحلقة|حلقة|ep|episode|e)\s*(\d+)/i) || (item.title || "").match(/(\d+)/);
            if (eMatch) epNum = parseInt(eMatch[1], 10);
        }
        return { seasonNum, epNum };
    }

    getSeriesName(item) {
        if (!item) return null;
        if (item.series_title && item.series_title.trim()) {
            return item.series_title.trim();
        }
        if (item.folder) {
            const f = item.folder.replace(/\\/g, "/");
            const parts = f.split("/").filter(Boolean);
            if (f.toLowerCase().startsWith("series/")) {
                if (parts.length >= 2 && parts[1]) {
                    return parts[1].trim();
                }
            } else if (!f.toLowerCase().startsWith("movies")) {
                if (parts.length >= 2 && parts[0]) {
                    return parts[0].trim();
                } else if (parts.length === 1 && !/^\d+$/.test(parts[0])) {
                    const rawF = (item.filename || "").replace(/\.[^/.]+$/, "").replace(/ز/g, ".").trim();
                    if (/^\d+$/.test(rawF) || (item.title && /(?:الحلقة|حلقة|ep|episode)/i.test(item.title))) {
                        return parts[0].trim();
                    }
                }
            }
        }
        if (item.title) {
            const t = item.title.trim();
            if (t.includes(" - ")) {
                const parts = t.split(" - ");
                const candidate = parts[0].trim();
                if (candidate && (!item.folder || !item.folder.toLowerCase().startsWith("movies"))) {
                    return candidate;
                }
            }
            const match = t.match(/^(.+?)\s+(?:الموسم\s*\d+\s*)?(?:الحلقة|حلقة|ep|episode)\s*\d+/i);
            if (match && match[1]) {
                return match[1].trim();
            }
        }
        return null;
    }

    cleanEpisodeTitleInGroup(title, seriesName) {
        if (!title) return "حلقة";
        let cleaned = title;
        if (seriesName && cleaned.startsWith(seriesName)) {
            cleaned = cleaned.substring(seriesName.length).trim();
            if (cleaned.startsWith("-")) cleaned = cleaned.substring(1).trim();
        }
        cleaned = cleaned.replace(/^\d+\s*[-_:]\s*/, "").trim();
        if (/^\d+$/.test(cleaned)) {
            return "الحلقة " + cleaned;
        }
        return cleaned || title;
    }

    openSeriesModal(seriesName) {
        this.currentOpenSeriesName = seriesName;
        const overlay = document.getElementById("downloadedSeriesOverlay");
        if (!overlay) return;

        const allItems = Array.from(this.items.values());
        const rawEps = allItems.filter(item => {
            return item.status === "completed" && this.getSeriesName(item) === seriesName;
        });

        if (rawEps.length === 0) {
            this.closeSeriesModal();
            showToast("لا توجد حلقات محملة");
            return;
        }

        const seenEpKeys = new Set();
        const eps = [];
        rawEps.forEach(ep => {
            const cleanT = this.cleanEpisodeTitleInGroup(ep.title, seriesName).trim().toLowerCase();
            const se = this.parseSeasonEp(ep);
            const epKey = (se.epNum > 0) ? `S${se.seasonNum}E${se.epNum}` : `T_${cleanT}`;

            if (!seenEpKeys.has(epKey)) {
                seenEpKeys.add(epKey);
                eps.push(ep);
            } else {
                const existingIdx = eps.findIndex(e => {
                    const eSe = this.parseSeasonEp(e);
                    return (eSe.epNum > 0 && eSe.seasonNum === se.seasonNum && eSe.epNum === se.epNum) ||
                           (eSe.epNum === 0 && this.cleanEpisodeTitleInGroup(e.title, seriesName).trim().toLowerCase() === cleanT);
                });
                if (existingIdx !== -1) {
                    const existingQual = parseInt(eps[existingIdx].quality) || 0;
                    const currentQual = parseInt(ep.quality) || 0;
                    if (currentQual > existingQual) {
                        eps[existingIdx] = ep;
                    }
                }
            }
        });

        eps.sort((a, b) => {
            const seA = this.parseSeasonEp(a);
            const seB = this.parseSeasonEp(b);
            if (seA.seasonNum !== seB.seasonNum) return seA.seasonNum - seB.seasonNum;
            if (seA.epNum !== seB.epNum) return seA.epNum - seB.epNum;
            return (a.createdAt || 0) - (b.createdAt || 0);
        });

        const titleEl = document.getElementById("downloadedSeriesTitle");
        const metaEl = document.getElementById("downloadedSeriesMeta");
        const listEl = document.getElementById("downloadedEpisodesList");
        const imgEl = document.getElementById("downloadedSeriesPosterImg");
        const placeholderEl = document.getElementById("downloadedSeriesPosterPlaceholder");

        if (titleEl) titleEl.textContent = seriesName;

        const totalBytes = eps.reduce((acc, ep) => acc + (ep.totalBytes || ep.downloadedBytes || 0), 0);
        const totalSizeText = formatBytes(totalBytes);
        if (metaEl) metaEl.textContent = `${eps.length} ${eps.length === 1 ? 'حلقة محملة' : 'حلقات محملة'} • ${totalSizeText}`;

        const posterItem = eps.find(e => e.poster && e.poster.length > 0);
        if (posterItem && posterItem.poster && imgEl && placeholderEl) {
            imgEl.src = posterItem.poster;
            imgEl.style.display = "block";
            placeholderEl.style.display = "none";
        } else if (imgEl && placeholderEl) {
            imgEl.style.display = "none";
            placeholderEl.style.display = "flex";
        }

        if (listEl) {
            listEl.innerHTML = "";
            eps.forEach(ep => {
                const epCard = document.createElement("div");
                epCard.className = "downloaded-ep-card ios-glow";
                const cleanTitle = this.cleanEpisodeTitleInGroup(ep.title, seriesName);
                const epSize = formatBytes(ep.totalBytes || ep.downloadedBytes || 0);
                const epQuality = ep.quality || "1080p";
                const hasSub = ep.subUrl && ep.subUrl.length > 0;

                epCard.innerHTML = `
                    <div class="downloaded-ep-info">
                        <div class="downloaded-ep-title">${cleanTitle}</div>
                        <div class="downloaded-ep-meta">
                            <span class="completed-badge">✓ محملة</span>
                            <span class="completed-quality-badge">${epQuality}</span>
                            <span style="font-size:11px;color:#AEAEB2;" dir="ltr">${epSize}</span>
                            ${hasSub ? '<span class="completed-quality-badge" style="color:#0A84FF;">CC ترجمة</span>' : ''}
                        </div>
                    </div>
                    <div class="downloaded-ep-actions">
                        <button class="downloaded-ep-play-btn" onclick="downloadManager.play('${ep.id}', '${escapeQuote(ep.title)}')">
                            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="currentColor">
                                <path fill-rule="evenodd" d="M4.5 5.653c0-1.426 1.529-2.33 2.779-1.643l11.54 6.348c1.295.712 1.295 2.573 0 3.285L7.28 19.991c-1.25.687-2.779-.217-2.779-1.643V5.653z" clip-rule="evenodd" />
                            </svg>
                            <span>مشاهدة</span>
                        </button>
                        <button class="downloaded-ep-delete-btn" onclick="downloadManager.delete('${ep.id}')" title="حذف">
                            <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2" stroke="currentColor">
                                <path stroke-linecap="round" stroke-linejoin="round" d="M14.74 9l-.346 9m-4.788 0L9.26 9m9.968-3.21c.342.052.682.107 1.022.166m-1.022-.165L18.16 19.673a2.25 2.25 0 01-2.244 2.077H8.084a2.25 2.25 0 01-2.244-2.077L4.772 5.79m14.456 0a48.108 48.108 0 00-3.478-.397m-12 .562c.34-.059.68-.114 1.022-.165m0 0a48.11 48.11 0 013.478-.397m7.5 0v-.916c0-1.18-.91-2.164-2.09-2.201a51.964 51.964 0 00-3.32 0c-1.18.037-2.09 1.022-2.09 2.201v.916m7.5 0a48.667 48.667 0 00-7.5 0" />
                            </svg>
                        </button>
                    </div>
                `;
                listEl.appendChild(epCard);
            });
        }

        overlay.classList.add("active");
    }

    closeSeriesModal() {
        this.currentOpenSeriesName = null;
        const overlay = document.getElementById("downloadedSeriesOverlay");
        if (overlay) overlay.classList.remove("active");
    }

    toggleSeriesGroup(seriesName) {
        if (this.expandedSeries.has(seriesName)) {
            this.expandedSeries.delete(seriesName);
            this.collapsedSeries.add(seriesName);
        } else {
            this.expandedSeries.add(seriesName);
            this.collapsedSeries.delete(seriesName);
        }
        const cards = document.querySelectorAll('.series-group-card');
        cards.forEach(card => {
            if (card.getAttribute('data-series-name') === seriesName) {
                card.classList.toggle('expanded', this.expandedSeries.has(seriesName));
            }
        });
    }

    checkBatteryStatus() {
        const banner = document.getElementById("batteryOptBanner");
        if (!banner) return;
        if (window.AndroidNative && window.AndroidNative.isIgnoringBatteryOptimizations) {
            try {
                const isIgnored = window.AndroidNative.isIgnoringBatteryOptimizations();
                if (isIgnored) {
                    banner.style.display = "none";
                    return;
                } else {
                    banner.style.display = "flex";
                }
            } catch (e) {
                banner.style.display = "none";
            }
        } else {
            banner.style.display = "none";
        }
    }

    refreshWithVerification(showLoader = false) {
        this.checkBatteryStatus();
        const loader = document.getElementById("downloadsLoadingOverlay");
        if (showLoader && loader) {
            loader.style.display = "flex";
        }
        if (window.AndroidNative) {
            try {
                let jsonStr = null;
                if (window.AndroidNative.syncDownloads) {
                    jsonStr = window.AndroidNative.syncDownloads();
                } else if (window.AndroidNative.rescanLocalDownloads) {
                    jsonStr = window.AndroidNative.rescanLocalDownloads();
                }
                if (!jsonStr && window.AndroidNative.getDownloadsJson) {
                    jsonStr = window.AndroidNative.getDownloadsJson();
                }
                if (jsonStr) {
                    const list = (typeof jsonStr === "string") ? JSON.parse(jsonStr) : jsonStr;
                    this.items.clear();
                    list.forEach(item => {
                        item.progress = Math.max(0, Math.min(100, Math.round(item.progress || 0)));
                        this.items.set(item.id, item);
                    });
                }
            } catch (e) {
                console.error("Failed to sync downloads", e);
            }
        }
        this.renderFullList();

        if (navigator.onLine) {
            this.items.forEach(item => {
                if (item.status === "completed") {
                    const hasMarkers = localStorage.getItem("slate_download_markers_" + item.id);
                    const hasPoster = localStorage.getItem("slate_download_poster_" + item.id) || (item.poster && item.poster.length > 0);
                    if (!hasMarkers || !hasPoster) {
                        const numericEpId = String(item.id).replace(/^local_/, "");
                        if (numericEpId && /^\d+$/.test(numericEpId)) {
                            fetch("/files?ep_id=" + numericEpId)
                                .then(r => r.json())
                                .then(data => {
                                    if (data) {
                                        const m = extractMarkers(data);
                                        if (m && (m.intro || m.outro || (m.cuts && m.cuts.length > 0))) {
                                            helperSaveMarkers(item.id, m);
                                        }
                                        const p = data.poster || (data.item && data.item.image);
                                        if (p) {
                                            item.poster = p;
                                            localStorage.setItem("slate_download_poster_" + item.id, p);
                                            localStorage.setItem("slate_ep_poster_" + item.id, p);
                                        }
                                    }
                                })
                                .catch(() => {});
                        }
                    }
                }
            });
        }

        if (showLoader && loader) {
            setTimeout(() => {
                loader.style.display = "none";
            }, 350);
        }
    }

    init() {
        this.refreshWithVerification(false);

        // Resume processing any pending queued downloads
        setTimeout(() => {
            const hasQueued = Array.from(this.items.values()).some(i => i.status === "queued" || i.status === "downloading");
            if (hasQueued) {
                this.processQueue();
            }
        }, 1200);

        if (!this.pollTimer) {
            this.pollTimer = setInterval(() => {
                if (window.AndroidNative && window.AndroidNative.getDownloadsJson) {
                    try {
                        const list = JSON.parse(window.AndroidNative.getDownloadsJson());
                        let hasNewOrDeleted = false;
                        const listIds = new Set(list.map(i => String(i.id)));

                        list.forEach(item => {
                            item.progress = Math.max(0, Math.min(100, Math.round(item.progress || 0)));
                            const existing = this.items.get(item.id);
                            if (!existing) {
                                hasNewOrDeleted = true;
                                this.items.set(item.id, item);
                            } else {
                                if (existing.status === "downloading" && item.status === "downloading") {
                                    item.progress = Math.max(existing.progress || 0, item.progress || 0);
                                    if (item.downloadedBytes && existing.downloadedBytes) {
                                        item.downloadedBytes = Math.max(existing.downloadedBytes, item.downloadedBytes);
                                    }
                                }
                                if (existing.progress !== item.progress || existing.status !== item.status || existing.downloadedBytes !== item.downloadedBytes) {
                                    this.items.set(item.id, item);
                                    this.requestItemUIUpdate(item.id);
                                }
                            }
                        });

                        // Remove items deleted natively (unless recently queued in memory)
                        for (const [id, item] of this.items.entries()) {
                            if (!listIds.has(String(id))) {
                                if (Date.now() - (item.createdAt || 0) > 4000) {
                                    this.items.delete(id);
                                    hasNewOrDeleted = true;
                                }
                            }
                        }

                        if (hasNewOrDeleted) {
                            this.renderFullList();
                            if (this.currentOpenSeriesName) {
                                const hasEps = Array.from(this.items.values()).some(e => e.status === "completed" && this.getSeriesName(e) === this.currentOpenSeriesName);
                                if (hasEps) {
                                    this.openSeriesModal(this.currentOpenSeriesName);
                                } else {
                                    this.closeSeriesModal();
                                }
                            }
                        }
                    } catch (e) {}
                }
            }, 800);
        }
    }

    setAllDownloads(list) {
        if (!Array.isArray(list)) return;
        this.items.clear();
        list.forEach(item => {
            item.progress = Math.max(0, Math.min(100, Math.round(item.progress || 0)));
            this.items.set(item.id, item);
        });
        this.renderFullList();
        const loader = document.getElementById("downloadsLoadingOverlay");
        if (loader) loader.style.display = "none";

        const overlay = document.getElementById("downloadedSeriesOverlay");
        if (overlay && overlay.classList.contains("active") && this.currentOpenSeriesName) {
            const hasEps = Array.from(this.items.values()).some(e => e.status === "completed" && this.getSeriesName(e) === this.currentOpenSeriesName);
            if (hasEps) {
                this.openSeriesModal(this.currentOpenSeriesName);
            } else {
                this.closeSeriesModal();
            }
        }
    }

    onUpdate(itemData) {
        try {
            const item = typeof itemData === "string" ? JSON.parse(itemData) : itemData;
            item.progress = Math.max(0, Math.min(100, Math.round(item.progress || 0)));
            const existing = this.items.get(item.id);
            const isNew = !existing;

            if (existing && existing.status === "downloading" && item.status === "downloading") {
                item.progress = Math.max(existing.progress || 0, item.progress || 0);
                if (item.downloadedBytes && existing.downloadedBytes) {
                    item.downloadedBytes = Math.max(existing.downloadedBytes, item.downloadedBytes);
                }
            }

            this.items.set(item.id, item);
            this.notifyUpdateListeners(item);

            if (isNew) {
                this.renderFullList();
            } else {
                this.requestItemUIUpdate(item.id);
            }
        } catch (e) {
            console.error("Error processing download update", e);
        }
    }

    onCancel(id) {
        this.items.delete(id);
        this.notifyUpdateListeners({ id: id, status: "cancelled" });
        this.renderFullList();
    }

    waitForCompletion(id) {
        return new Promise((resolve) => {
            const current = this.items.get(id);
            if (current && (current.status === "completed" || current.status === "failed" || current.status === "paused" || current.status === "cancelled")) {
                resolve(current);
                return;
            }

            let pollTimer = null;
            let resolved = false;

            const cleanup = () => {
                if (resolved) return;
                resolved = true;
                this.removeUpdateListener(listener);
                if (pollTimer) clearInterval(pollTimer);
            };

            const listener = (item) => {
                if (item && String(item.id) === String(id)) {
                    if (item.status === "completed" || item.status === "failed" || item.status === "paused" || item.status === "cancelled") {
                        cleanup();
                        resolve(item);
                    }
                }
            };

            this.addUpdateListener(listener);

            pollTimer = setInterval(() => {
                const item = this.items.get(id);
                if (!item || item.status === "completed" || item.status === "failed" || item.status === "paused" || item.status === "cancelled") {
                    cleanup();
                    resolve(item || { id: id, status: "cancelled" });
                }
            }, 500);
        });
    }

    requestItemUIUpdate(id) {
        this.pendingUpdates.add(id);
        if (!this.throttleTimer) {
            this.throttleTimer = setTimeout(() => {
                this.flushItemUIUpdates();
            }, this.updateInterval);
        }
    }

    flushItemUIUpdates() {
        this.throttleTimer = null;
        for (const id of this.pendingUpdates) {
            const item = this.items.get(id);
            if (item) {
                this.updateSingleItemDOM(item);
            }
        }
        this.pendingUpdates.clear();
    }

    renderActionButtons(item) {
        if (item.status === "downloading") {
            return `
                <button class="download-btn pause" onclick="downloadManager.pause('${item.id}')">إيقاف مؤقت</button>
                <button class="download-btn cancel" onclick="downloadManager.cancel('${item.id}')">إلغاء</button>
            `;
        } else if (item.status === "paused" || item.status === "waiting_network") {
            return `
                <button class="download-btn resume" onclick="downloadManager.resume('${item.id}')">استئناف</button>
                <button class="download-btn cancel" onclick="downloadManager.cancel('${item.id}')">إلغاء</button>
            `;
        } else if (item.status === "queued") {
            return `
                <button class="download-btn pause" onclick="downloadManager.pause('${item.id}')">في الانتظار</button>
                <button class="download-btn cancel" onclick="downloadManager.cancel('${item.id}')">إلغاء</button>
            `;
        } else if (item.status === "failed") {
            return `
                <button class="download-btn resume" onclick="downloadManager.resume('${item.id}')">إعادة المحاولة</button>
                <button class="download-btn cancel" onclick="downloadManager.cancel('${item.id}')">إلغاء</button>
            `;
        } else if (item.status === "completed") {
            return `
                <button class="player-btn ios-glow" title="تشغيل" onclick="downloadManager.play('${item.id}', '${escapeQuote(item.title)}')">
                    <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2" stroke="currentColor"><path stroke-linecap="round" stroke-linejoin="round" d="M5.25 5.653c0-.856.917-1.398 1.665-.986l11.54 6.348a1.125 1.125 0 010 1.971l-11.54 6.347a1.125 1.125 0 01-1.665-.986V5.653z" /></svg>
                </button>
                <button class="fav-button ios-glow" title="حذف" onclick="downloadManager.delete('${item.id}')" style="width: 40px; height: 40px; border-radius: 50%; background: rgba(255, 69, 58, 0.15); border-color: rgba(255, 69, 58, 0.3);">
                    <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2" stroke="#FF453A" style="width:18px;height:18px;"><path stroke-linecap="round" stroke-linejoin="round" d="M14.74 9l-.346 9m-4.788 0L9.26 9m9.968-3.21c.342.052.682.107 1.022.166m-1.022-.165L18.16 19.673a2.25 2.25 0 01-2.244 2.077H8.084a2.25 2.25 0 01-2.244-2.077L4.772 5.79m14.56 0a33.514 33.514 0 00-3.211-.214m-3.21.215A33.510 33.510 0 0112 5.5c-2.355 0-4.704.072-7.054.214m10.050 0V4.875c0-.621-.504-1.125-1.125-1.125h-4.125c-.621 0-1.125.504-1.125 1.125v.325m5.05 0H9.55" /></svg>
                </button>
            `;
        }
        return "";
    }

    updateSingleItemDOM(item) {
        const el = document.querySelector(`[data-download-id="${item.id}"]`);
        if (!el) {
            this.renderFullList();
            return;
        }

        const statusEl = el.querySelector(".download-item-status");
        const bytesEl = el.querySelector(".download-item-bytes");
        const fillEl = el.querySelector(".download-progress-fill");
        const percentEl = el.querySelector(".download-percent");
        const actionsEl = el.querySelector(".download-actions");

        let statusText = "جاري التحميل...";
        if (item.status === "paused") statusText = "موقوف مؤقتاً";
        if (item.status === "waiting_network") statusText = "في انتظار الإنترنت";
        if (item.status === "queued") statusText = "في قائمة الانتظار";
        if (item.status === "failed") statusText = "فشل التحميل";
        if (item.status === "completed") statusText = "مكتمل";

        if (statusEl) statusEl.textContent = statusText;
        if (bytesEl) bytesEl.textContent = getDownloadBytesText(item);
        if (fillEl) fillEl.style.width = `${item.progress}%`;
        if (percentEl) percentEl.textContent = `${item.progress}%`;
        if (actionsEl) actionsEl.innerHTML = this.renderActionButtons(item);

        if (item.status === "completed" && this.currentTab === "active") {
            this.renderFullList();
        }
    }

    renderFullList() {
        const listContainer = document.getElementById("downloadsListContainer");
        if (!listContainer) return;

        const tabActive = document.getElementById("tabActive");
        const tabCompleted = document.getElementById("tabCompleted");

        const allItems = Array.from(this.items.values());
        const activeCount = allItems.filter(item => item.status !== "completed").length;
        const completedCount = allItems.filter(item => item.status === "completed").length;

        if (tabActive) tabActive.textContent = `التحميلات الجارية (${activeCount})`;
        if (tabCompleted) tabCompleted.textContent = `التحميلات المكتملة (${completedCount})`;

        if (this.currentTab === "active" && activeCount === 0 && completedCount > 0 && !this.userSelectedTab) {
            this.currentTab = "completed";
            if (tabActive) tabActive.classList.remove("active");
            if (tabCompleted) tabCompleted.classList.add("active");
        }

        listContainer.innerHTML = "";

        const items = allItems.filter(item => {
            if (this.currentTab === "active") {
                return item.status !== "completed";
            } else {
                return item.status === "completed";
            }
        });

        if (items.length === 0) {
            listContainer.innerHTML = '<div style="color:#8E8E93;text-align:center;padding:40px 20px;font-size:14px;font-family:\'Readex Pro\'">لا توجد تحميلات في هذا القسم.</div>';
            return;
        }

        const movies = [];
        const seriesMap = new Map();

        items.forEach(item => {
            const seriesName = this.getSeriesName(item);
            if (seriesName) {
                if (!seriesMap.has(seriesName)) {
                    seriesMap.set(seriesName, []);
                }
                seriesMap.get(seriesName).push(item);
            } else {
                movies.push(item);
            }
        });

        if (this.currentTab === "completed") {
            seriesMap.forEach((rawEps, seriesName) => {
                const seenEpKeys = new Set();
                const eps = [];
                rawEps.forEach(ep => {
                    const cleanT = this.cleanEpisodeTitleInGroup(ep.title, seriesName).trim().toLowerCase();
                    const se = this.parseSeasonEp(ep);
                    const epKey = (se.epNum > 0) ? `S${se.seasonNum}E${se.epNum}` : `T_${cleanT}`;

                    if (!seenEpKeys.has(epKey)) {
                        seenEpKeys.add(epKey);
                        eps.push(ep);
                    } else {
                        const existingIdx = eps.findIndex(e => {
                            const eSe = this.parseSeasonEp(e);
                            return (eSe.epNum > 0 && eSe.seasonNum === se.seasonNum && eSe.epNum === se.epNum) ||
                                   (eSe.epNum === 0 && this.cleanEpisodeTitleInGroup(e.title, seriesName).trim().toLowerCase() === cleanT);
                        });
                        if (existingIdx !== -1) {
                            const existingQual = parseInt(eps[existingIdx].quality) || 0;
                            const currentQual = parseInt(ep.quality) || 0;
                            if (currentQual > existingQual) {
                                eps[existingIdx] = ep;
                            }
                        }
                    }
                });

                const totalBytes = eps.reduce((acc, ep) => acc + (ep.totalBytes || ep.downloadedBytes || 0), 0);
                const sizeText = formatBytes(totalBytes);
                const posterItem = eps.find(e => e.poster && e.poster.length > 0);
                const posterUrl = posterItem ? posterItem.poster : "";

                const card = document.createElement("div");
                card.className = "completed-media-card ios-glow";
                card.onclick = () => this.openSeriesModal(seriesName);

                card.innerHTML = `
                    <div class="completed-media-poster-wrap">
                        ${posterUrl ? `<img src="${posterUrl}" alt="${seriesName}" class="completed-media-poster" onerror="this.style.display='none'; this.nextElementSibling.style.display='flex';" />` : ''}
                        <div class="completed-media-placeholder" style="${posterUrl ? 'display:none;' : ''}">
                            <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="1.8" stroke="currentColor">
                                <path stroke-linecap="round" stroke-linejoin="round" d="M3.375 19.5h17.25m-17.25 0a1.125 1.125 0 01-1.125-1.125M3.375 19.5h7.5c.621 0 1.125-.504 1.125-1.125m-9.75 0V5.625m0 12.75v-1.5c0-.621.504-1.125 1.125-1.125m18.375 2.625V5.625m0 12.75c0 .621-.504 1.125-1.125 1.125m1.125-1.125v-1.5c0-.621-.504-1.125-1.125-1.125m0 3.75h-7.5A1.125 1.125 0 0112 18.375m9.75-12.75c0-.621-.504-1.125-1.125-1.125H4.5c-.621 0-1.125.504-1.125 1.125m19.5 0v1.5c0 .621-.504 1.125-1.125 1.125M3.375 5.625v1.5c0 .621.504 1.125 1.125 1.125m0 0h16.5m-16.5 0c.621 0 1.125.504 1.125 1.125v4.5c0 .621-.504 1.125-1.125 1.125m16.5-6.75c-.621 0-1.125.504-1.125 1.125v4.5c0 .621.504 1.125 1.125 1.125" />
                            </svg>
                        </div>
                    </div>
                    <div class="completed-media-info">
                        <div class="completed-media-title">${seriesName}</div>
                        <div class="completed-media-meta">
                            <span class="completed-badge">✓ ${eps.length} ${eps.length === 1 ? 'حلقة' : 'حلقات'}</span>
                            <span style="font-size:11.5px;color:#AEAEB2;" dir="ltr">${sizeText}</span>
                        </div>
                    </div>
                    <div class="completed-media-actions">
                        <button class="completed-action-btn play" onclick="event.stopPropagation(); downloadManager.openSeriesModal('${escapeQuote(seriesName)}')">
                            <span>عرض الحلقات</span>
                            <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2.5" stroke="currentColor" style="width:14px;height:14px;">
                                <path stroke-linecap="round" stroke-linejoin="round" d="M15.75 19.5L8.25 12l7.5-7.5" />
                            </svg>
                        </button>
                    </div>
                `;
                listContainer.appendChild(card);
            });

            const seenMovieKeys = new Set();
            const deduplicatedMovies = [];
            movies.forEach(m => {
                const key = (m.title || m.filename || m.localPath).trim().toLowerCase();
                if (!seenMovieKeys.has(key)) {
                    seenMovieKeys.add(key);
                    deduplicatedMovies.push(m);
                }
            });

            deduplicatedMovies.forEach(item => {
                const sizeText = formatBytes(item.totalBytes || item.downloadedBytes || 0);
                const card = document.createElement("div");
                card.className = "completed-media-card ios-glow";
                card.setAttribute("data-download-id", item.id);

                card.innerHTML = `
                    <div class="completed-media-poster-wrap">
                        ${item.poster ? `<img src="${item.poster}" alt="${item.title}" class="completed-media-poster" onerror="this.style.display='none'; this.nextElementSibling.style.display='flex';" />` : ''}
                        <div class="completed-media-placeholder" style="${item.poster ? 'display:none;' : ''}">
                            <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="1.8" stroke="currentColor">
                                <path stroke-linecap="round" stroke-linejoin="round" d="M3.375 19.5h17.25m-17.25 0a1.125 1.125 0 01-1.125-1.125M3.375 19.5h7.5c.621 0 1.125-.504 1.125-1.125m-9.75 0V5.625m0 12.75v-1.5c0-.621.504-1.125 1.125-1.125m18.375 2.625V5.625m0 12.75c0 .621-.504 1.125-1.125 1.125m1.125-1.125v-1.5c0-.621-.504-1.125-1.125-1.125m0 3.75h-7.5A1.125 1.125 0 0112 18.375m9.75-12.75c0-.621-.504-1.125-1.125-1.125H4.5c-.621 0-1.125.504-1.125 1.125m19.5 0v1.5c0 .621-.504 1.125-1.125 1.125M3.375 5.625v1.5c0 .621.504 1.125 1.125 1.125m0 0h16.5m-16.5 0c.621 0 1.125.504 1.125 1.125v4.5c0 .621-.504 1.125-1.125 1.125m16.5-6.75c-.621 0-1.125.504-1.125 1.125v4.5c0 .621.504 1.125 1.125 1.125" />
                            </svg>
                        </div>
                    </div>
                    <div class="completed-media-info">
                        <div class="completed-media-title">${item.title}</div>
                        <div class="completed-media-meta">
                            <span class="completed-badge">✓ فيلم مكتمل</span>
                            <span class="completed-quality-badge">${item.quality || '1080p'}</span>
                            <span style="font-size:11.5px;color:#AEAEB2;" dir="ltr">${sizeText}</span>
                        </div>
                    </div>
                    <div class="completed-media-actions">
                        <button class="completed-action-btn play" onclick="downloadManager.play('${item.id}', '${escapeQuote(item.title)}')">
                            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="currentColor" style="width:14px;height:14px;">
                                <path fill-rule="evenodd" d="M4.5 5.653c0-1.426 1.529-2.33 2.779-1.643l11.54 6.348c1.295.712 1.295 2.573 0 3.285L7.28 19.991c-1.25.687-2.779-.217-2.779-1.643V5.653z" clip-rule="evenodd" />
                            </svg>
                            <span>تشغيل</span>
                        </button>
                        <button class="completed-action-btn delete" onclick="downloadManager.delete('${item.id}')" title="حذف">
                            <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2" stroke="currentColor">
                                <path stroke-linecap="round" stroke-linejoin="round" d="M14.74 9l-.346 9m-4.788 0L9.26 9m9.968-3.21c.342.052.682.107 1.022.166m-1.022-.165L18.16 19.673a2.25 2.25 0 01-2.244 2.077H8.084a2.25 2.25 0 01-2.244-2.077L4.772 5.79m14.456 0a48.108 48.108 0 00-3.478-.397m-12 .562c.34-.059.68-.114 1.022-.165m0 0a48.11 48.11 0 013.478-.397m7.5 0v-.916c0-1.18-.91-2.164-2.09-2.201a51.964 51.964 0 00-3.32 0c-1.18.037-2.09 1.022-2.09 2.201v.916m7.5 0a48.667 48.667 0 00-7.5 0" />
                            </svg>
                        </button>
                    </div>
                `;
                listContainer.appendChild(card);
            });
            return;
        }

        seriesMap.forEach((eps, seriesName) => {
            eps.sort((a, b) => {
                const seA = this.parseSeasonEp(a);
                const seB = this.parseSeasonEp(b);
                if (seA.seasonNum !== seB.seasonNum) return seA.seasonNum - seB.seasonNum;
                if (seA.epNum !== seB.epNum) return seA.epNum - seB.epNum;
                return (a.createdAt || 0) - (b.createdAt || 0);
            });

            if (!this.expandedSeries.has(seriesName) && !this.collapsedSeries.has(seriesName)) {
                this.expandedSeries.add(seriesName);
            }
            const isExpanded = this.expandedSeries.has(seriesName);

            const totalEps = eps.length;
            const activeCount = eps.filter(e => e.status === "downloading" || e.status === "queued" || e.status === "waiting_network").length;
            const metaText = `${totalEps} ${totalEps === 1 ? 'حلقة' : 'حلقات'} (${activeCount} نشطة)`;

            let avgProgress = 0;
            if (activeCount > 0) {
                const activeEps = eps.filter(e => e.status === "downloading" || e.status === "queued" || e.status === "paused");
                if (activeEps.length > 0) {
                    avgProgress = Math.round(activeEps.reduce((acc, cur) => acc + (cur.progress || 0), 0) / activeEps.length);
                }
            }

            const groupDiv = document.createElement("div");
            groupDiv.className = `series-group-card ios-glow ${isExpanded ? "expanded" : ""}`;
            groupDiv.setAttribute("data-series-name", seriesName);

            let epsHTML = "";
            eps.forEach(ep => {
                let actionsHTML = this.renderActionButtons(ep);
                let statusText = "جاري التحميل...";
                if (ep.status === "paused") statusText = "موقوف مؤقتاً";
                if (ep.status === "waiting_network") statusText = "في انتظار الإنترنت";
                if (ep.status === "queued") statusText = "في قائمة الانتظار";
                if (ep.status === "failed") statusText = "فشل التحميل";

                epsHTML += `
                    <div class="download-item" data-download-id="${ep.id}">
                        <div class="download-item-header">
                            <span class="download-item-title">${this.cleanEpisodeTitleInGroup(ep.title, seriesName)}</span>
                        </div>
                        <div class="download-item-meta">
                            <span class="download-item-status">${statusText}</span>
                            <span class="download-item-bytes" dir="ltr">${getDownloadBytesText(ep)}</span>
                        </div>
                        <div class="download-progress-container">
                            <div class="download-progress-bar">
                                <div class="download-progress-fill" style="width: ${ep.progress}%"></div>
                            </div>
                            <span class="download-percent">${ep.progress}%</span>
                        </div>
                        <div class="download-actions">
                            ${actionsHTML}
                        </div>
                    </div>
                `;
            });

            const hasActiveDownloading = eps.some(e => e.status === "downloading" || e.status === "queued" || e.status === "waiting_network");

            const toggleBtn = hasActiveDownloading ? `
                <button class="series-group-btn pause" onclick="event.stopPropagation(); downloadManager.pauseAll('${escapeQuote(seriesName)}')" title="إيقاف الكل">
                    <svg xmlns="http://www.w3.org/2000/svg" fill="currentColor" viewBox="0 0 24 24">
                        <path d="M6 4h4v16H6V4zm8 0h4v16h-4V4z"/>
                    </svg>
                </button>
            ` : `
                <button class="series-group-btn resume" onclick="event.stopPropagation(); downloadManager.resumeAll('${escapeQuote(seriesName)}')" title="استئناف الكل">
                    <svg xmlns="http://www.w3.org/2000/svg" fill="currentColor" viewBox="0 0 24 24">
                        <path d="M8 5v14l11-7z"/>
                    </svg>
                </button>
            `;

            const cancelBtn = `
                <button class="series-group-btn cancel" onclick="event.stopPropagation(); downloadManager.cancelAll('${escapeQuote(seriesName)}')" title="إلغاء الكل">
                    <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2.2" stroke="currentColor">
                        <path stroke-linecap="round" stroke-linejoin="round" d="M6 18L18 6M6 6l12 12" />
                    </svg>
                </button>
            `;

            groupDiv.innerHTML = `
                <div class="series-group-header" onclick="downloadManager.toggleSeriesGroup('${escapeQuote(seriesName)}')">
                    <div class="series-group-info">
                        <div class="series-group-title">${seriesName}</div>
                        <div class="series-group-meta">${metaText}</div>
                    </div>
                    <div class="series-group-actions" onclick="event.stopPropagation()">
                        ${toggleBtn}
                        ${cancelBtn}
                    </div>
                    <div class="series-group-chevron">
                        <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2.5" stroke="currentColor">
                            <path stroke-linecap="round" stroke-linejoin="round" d="M19.5 8.25l-7.5 7.5-7.5-7.5" />
                        </svg>
                    </div>
                </div>
                ${avgProgress > 0 ? `
                <div class="series-group-progress-wrap">
                    <div class="series-group-progress-bar">
                        <div class="series-group-progress-fill" style="width: ${avgProgress}%"></div>
                    </div>
                </div>
                ` : ""}
                <div class="series-episodes-container">
                    ${epsHTML}
                </div>
            `;
            listContainer.appendChild(groupDiv);
        });

        movies.forEach(item => {
            const div = document.createElement("div");
            div.className = "download-item ios-glow";
            div.setAttribute("data-download-id", item.id);

            let actionsHTML = this.renderActionButtons(item);
            let statusText = "جاري التحميل...";
            if (item.status === "paused") statusText = "موقوف مؤقتاً";
            if (item.status === "waiting_network") statusText = "في انتظار الإنترنت";
            if (item.status === "queued") statusText = "في قائمة الانتظار";
            if (item.status === "failed") statusText = "فشل التحميل";

            div.innerHTML = `
                <div class="download-item-header">
                    <span class="download-item-title">${item.title}</span>
                </div>
                <div class="download-item-meta">
                    <span class="download-item-status">${statusText}</span>
                    <span class="download-item-bytes" dir="ltr">${getDownloadBytesText(item)}</span>
                </div>
                <div class="download-progress-container">
                    <div class="download-progress-bar">
                        <div class="download-progress-fill" style="width: ${item.progress}%"></div>
                    </div>
                    <span class="download-percent">${item.progress}%</span>
                </div>
                <div class="download-actions">
                    ${actionsHTML}
                </div>
            `;
            listContainer.appendChild(div);
        });
    }

    pause(id) {
        if (this.isActionLocked(`pause_${id}`)) {
            showToast("لحظة...");
            return;
        }
        const item = this.items.get(id);
        if (!item || (item.status !== "downloading" && item.status !== "queued")) return;

        const wasDownloading = (item.status === "downloading");
        item.status = "paused";
        this.updateSingleItemDOM(item);
        this.notifyUpdateListeners(item);

        if (window.AndroidNative && window.AndroidNative.pauseDownload) {
            window.AndroidNative.pauseDownload(id);
        }

        if (wasDownloading) {
            setTimeout(() => this.processQueue(), 300);
        }
    }

    resume(id) {
        if (this.isActionLocked(`resume_${id}`)) {
            showToast("لحظة...");
            return;
        }
        const item = this.items.get(id);
        if (!item || (item.status !== "paused" && item.status !== "waiting_network" && item.status !== "failed")) return;

        item.status = "queued";
        this.updateSingleItemDOM(item);
        this.notifyUpdateListeners(item);

        if (window.AndroidNative && window.AndroidNative.resumeDownload) {
            window.AndroidNative.resumeDownload(id);
        }

        setTimeout(() => this.processQueue(), 100);
    }

    async cancel(id) {
        if (this.isActionLocked(`cancel_${id}`)) {
            return;
        }
        const item = this.items.get(id);
        const itemTitle = item ? (item.title || "هذا التحميل") : "هذا التحميل";
        const confirmed = await showCustomConfirm({
            title: "إلغاء التحميل",
            message: `هل تريد بالتأكيد إلغاء "${itemTitle}" وحذفه من القائمة؟`,
            confirmText: "إلغاء التحميل",
            cancelText: "تراجع",
            isDanger: true
        });
        if (confirmed) {
            const wasDownloading = item && (item.status === "downloading");
            if (window.AndroidNative && window.AndroidNative.cancelDownload) {
                window.AndroidNative.cancelDownload(id);
            }
            this.items.delete(id);
            this.notifyUpdateListeners({ id: id, status: "cancelled" });
            this.renderFullList();
            showToast("تم إلغاء التحميل");

            if (wasDownloading) {
                setTimeout(() => this.processQueue(), 300);
            }
        }
    }

    async pauseAll(seriesName) {
        const eps = Array.from(this.items.values()).filter(item => 
            this.getSeriesName(item) === seriesName && (item.status === "downloading" || item.status === "queued" || item.status === "waiting_network")
        );
        if (eps.length === 0) return;

        const ids = [];
        for (const ep of eps) {
            ep.status = "paused";
            ids.push(ep.id);
            this.notifyUpdateListeners(ep);
        }

        if (window.AndroidNative && window.AndroidNative.pauseBatchDownloads) {
            window.AndroidNative.pauseBatchDownloads(JSON.stringify(ids));
        } else {
            for (const id of ids) {
                if (window.AndroidNative && window.AndroidNative.pauseDownload) {
                    window.AndroidNative.pauseDownload(id);
                }
            }
        }

        this.renderFullList();
        showToast(`تم إيقاف جميع حلقات "${seriesName}" (${eps.length} حلقة)`);
    }

    async resumeAll(seriesName) {
        const eps = Array.from(this.items.values()).filter(item => 
            this.getSeriesName(item) === seriesName && (item.status === "paused" || item.status === "failed" || item.status === "waiting_network")
        );
        if (eps.length === 0) return;

        const ids = [];
        for (const ep of eps) {
            ep.status = "queued";
            ids.push(ep.id);
            this.notifyUpdateListeners(ep);
        }

        if (window.AndroidNative && window.AndroidNative.resumeBatchDownloads) {
            window.AndroidNative.resumeBatchDownloads(JSON.stringify(ids));
        } else {
            for (const id of ids) {
                if (window.AndroidNative && window.AndroidNative.resumeDownload) {
                    window.AndroidNative.resumeDownload(id);
                }
            }
        }

        this.renderFullList();
        showToast(`تم استئناف تحميل "${seriesName}" (${eps.length} حلقة)`);

        setTimeout(() => this.processQueue(), 100);
    }

    async cancelAll(seriesName) {
        const eps = Array.from(this.items.values()).filter(item => 
            this.getSeriesName(item) === seriesName && item.status !== "completed"
        );
        if (eps.length === 0) return;
        const confirmed = await showCustomConfirm({
            title: "إلغاء تحميل المسلسل",
            message: `هل تريد بالتأكيد إلغاء تحميل جميع حلقات مسلسل "${seriesName}" (${eps.length} حلقة)؟`,
            confirmText: "إلغاء الكل",
            cancelText: "تراجع",
            isDanger: true
        });
        if (confirmed) {
            const ids = [];
            for (const ep of eps) {
                ids.push(ep.id);
                this.items.delete(ep.id);
                this.notifyUpdateListeners({ id: ep.id, status: "cancelled" });
            }

            if (window.AndroidNative && window.AndroidNative.cancelBatchDownloads) {
                window.AndroidNative.cancelBatchDownloads(JSON.stringify(ids));
            } else {
                for (const id of ids) {
                    if (window.AndroidNative && window.AndroidNative.cancelDownload) {
                        window.AndroidNative.cancelDownload(id);
                    }
                }
            }

            this.renderFullList();
            showToast(`تم إلغاء حلقات "${seriesName}"`);
        }
    }

    async delete(id) {
        if (this.isActionLocked(`delete_${id}`)) {
            return;
        }
        const item = this.items.get(id);
        const itemTitle = item ? (item.title || "هذا الملف") : "هذا الملف";
        const confirmed = await showCustomConfirm({
            title: "حذف الملف",
            message: `هل تريد بالتأكيد حذف "${itemTitle}" نهائياً من جهازك؟`,
            confirmText: "حذف نهائي",
            cancelText: "تراجع",
            isDanger: true
        });
        if (confirmed) {
            if (window.AndroidNative && window.AndroidNative.deleteDownload) {
                window.AndroidNative.deleteDownload(id);
            }
            this.items.delete(id);
            this.renderFullList();

            if (this.currentOpenSeriesName) {
                const hasEps = Array.from(this.items.values()).some(e => e.status === "completed" && this.getSeriesName(e) === this.currentOpenSeriesName);
                if (hasEps) {
                    this.openSeriesModal(this.currentOpenSeriesName);
                } else {
                    this.closeSeriesModal();
                }
            }
            showToast("تم حذف الملف بنجاح");
        }
    }

       play(id, title) {
        if (window.AndroidNative && window.AndroidNative.isDownloaded) {
            const exists = window.AndroidNative.isDownloaded(id);
            if (!exists) {
                this.items.delete(id);
                this.renderFullList();
                if (this.currentOpenSeriesName) {
                    const hasEps = Array.from(this.items.values()).some(e => e.status === "completed" && this.getSeriesName(e) === this.currentOpenSeriesName);
                    if (hasEps) {
                        this.openSeriesModal(this.currentOpenSeriesName);
                    } else {
                        this.closeSeriesModal();
                    }
                }
                showToast("عذراً، هذا الملف غير موجود على ذاكرة الجهاز");
                return;
            }
        }
        if (this.currentOpenSeriesName) {
            this._returnToSeriesName = this.currentOpenSeriesName;
        }
        const item = this.items.get(id);
        const poster = (item && item.poster) ? item.poster : ((item && item.seriesPoster) ? item.seriesPoster : (localStorage.getItem("slate_download_poster_" + id) || localStorage.getItem("slate_ep_poster_" + id) || ""));
        if (this.currentOpenSeriesName) {
            this.closeSeriesModal();
        }
        document.body.classList.remove("downloads-open");
        if (item) {
            saveHistory({
                showId: item.folder || id,
                epId: id,
                title: title,
                image: poster,
                type: (item.folder && item.folder.includes("Series")) ? "EPISODE" : "MOVIE"
            });
        }
        openPlayer(title, id, poster);
    }
}

const downloadManager = new DownloadManager();

function showCustomConfirm({
    title = "تأكيد الإجراء",
    message = "هل تريد المتابعة؟",
    confirmText = "تأكيد",
    cancelText = "تراجع",
    isDanger = true
} = {}) {
    return new Promise((resolve) => {
        let overlay = document.getElementById("confirmModalOverlay");
        if (!overlay) {
            resolve(window.confirm(message));
            return;
        }

        const titleEl = document.getElementById("confirmDialogTitle");
        const msgEl = document.getElementById("confirmDialogMessage");
        const okBtn = document.getElementById("confirmDialogOkBtn");
        const cancelBtn = document.getElementById("confirmDialogCancelBtn");

        if (titleEl) titleEl.textContent = title;
        if (msgEl) msgEl.textContent = message;
        if (okBtn) {
            okBtn.textContent = confirmText;
            okBtn.className = isDanger ? "confirm-btn confirm-btn-danger" : "confirm-btn";
        }
        if (cancelBtn) cancelBtn.textContent = cancelText;

        const cleanup = (result) => {
            overlay.classList.remove("active");
            if (okBtn) okBtn.onclick = null;
            if (cancelBtn) cancelBtn.onclick = null;
            overlay.onclick = null;
            resolve(result);
        };

        if (okBtn) {
            okBtn.onclick = (e) => {
                e.stopPropagation();
                cleanup(true);
            };
        }

        if (cancelBtn) {
            cancelBtn.onclick = (e) => {
                e.stopPropagation();
                cleanup(false);
            };
        }

        overlay.onclick = (e) => {
            if (e.target === overlay) {
                cleanup(false);
            }
        };

        overlay.classList.add("active");
    });
}

function showToast(message) {
    let container = document.getElementById("toast-container");
    if (!container) {
        container = document.createElement("div");
        container.id = "toast-container";
        container.className = "ios-glow";
        document.body.appendChild(container);
    } else if (!container.classList.contains("ios-glow")) {
        container.classList.add("ios-glow");
    }
    container.textContent = message;
    container.classList.remove("show");
    void container.offsetWidth;
    container.classList.add("show");
    
    clearTimeout(window.toastTimeout);
    window.toastTimeout = setTimeout(() => {
        container.classList.remove("show");
    }, 2200);
}

function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "0 MB";
    if (bytes < 1024) return bytes + " B";
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + " KB";
    if (bytes < 1024 * 1024 * 1024) return (bytes / (1024 * 1024)).toFixed(2) + " MB";
    return (bytes / (1024 * 1024 * 1024)).toFixed(2) + " GB";
}

function getDownloadBytesText(item) {
    if (!item) return "0 MB / 0 MB";
    const downloaded = formatBytes(item.downloadedBytes);
    if (!item.totalBytes || item.totalBytes <= 0) {
        if (item.status === "completed" && item.downloadedBytes > 0) {
            return downloaded;
        }
        return `${downloaded} / ...`;
    }
    const total = formatBytes(item.totalBytes);
    return `${downloaded} / ${total}`;
}

function escapeQuote(str) {
    return String(str || "").replace(/'/g, "\\'");
}

function sanitizePath(str) {
    return downloadManager.sanitize(str);
}

window.onDownloadUpdate = function(itemJson) {
    downloadManager.onUpdate(itemJson);
    if (window.AndroidNative && window.AndroidNative.showProgressNotification && itemJson && itemJson.status === "downloading") {
        window.AndroidNative.showProgressNotification(String(itemJson.id), String(itemJson.title || ""), parseInt(itemJson.progress) || 0);
    }
};

window.onDownloadCancel = function(id) {
    downloadManager.onCancel(id);
};

window.onNetworkLost = function() {
    showToast("انقطع الإنترنت - توقف مؤقتاً");
};

window.onNetworkRestored = function() {
    showToast("تم الاتصال - استئناف التحميل");
    if (typeof downloadManager !== "undefined") {
        Array.from(downloadManager.items.values()).forEach(item => {
            if (item.status === "failed") {
                item.status = "queued";
                downloadManager.notifyUpdateListeners(item);
                downloadManager.updateSingleItemDOM(item);
            }
        });
        downloadManager.processQueue();
    }
    if (window.AndroidNative && window.AndroidNative.resumeQueuedDownloads) {
        window.AndroidNative.resumeQueuedDownloads();
    }
};

window.pauseItem = function(id) { downloadManager.pause(id); };
window.resumeItem = function(id) { downloadManager.resume(id); };
window.cancelItem = function(id) { downloadManager.cancel(id); };
window.deleteItem = function(id) { downloadManager.delete(id); };
window.playOfflineItem = function(id, title) { downloadManager.play(id, title); };

async function fetchEpisodeDataWithRetry(epId, maxAttempts = 3) {
    for (let i = 0; i < maxAttempts; i++) {
        try {
            const res = await fetch("/files?ep_id=" + epId);
            if (res.ok) {
                const data = await res.json();
                if (data && data.videos && data.videos.length > 0) {
                    return data;
                }
            }
        } catch (err) {}
        if (i < maxAttempts - 1) {
            await new Promise(r => setTimeout(r, 600 * (i + 1)));
        }
    }
    return null;
}

function promptQualitySelection(videos, callback) {
    const overlay = document.getElementById("qualitySelectOverlay");
    const list = document.getElementById("qualityModalList");
    const confirmBtn = document.getElementById("qualityModalConfirmBtn");
    const closeBtn = document.getElementById("qualityModalCloseBtn");
    const rememberCheckbox = document.getElementById("rememberQualityCheckbox");
    
    if (!overlay || !list || !videos || videos.length === 0) {
        const best = videos && videos.length > 0 ? videos.sort((a, b) => (parseInt(b.quality) || 0) - (parseInt(a.quality) || 0))[0] : { quality: "1080", url: "" };
        callback(best);
        return;
    }

    if (rememberCheckbox) {
        rememberCheckbox.checked = localStorage.getItem("remember_download_quality") === "true";
    }

    list.innerHTML = "";
    let preferred = localStorage.getItem("preferred_download_quality") || (videos[0] ? videos[0].quality : "1080");
    let selectedVideo = videos.find(v => v.quality === preferred) || videos[0];

    videos.forEach(v => {
        const isSelected = selectedVideo.quality === v.quality;
        const row = document.createElement("div");
        row.className = "quality-choice-row" + (isSelected ? " selected" : "");
        row.style.cssText = `display: flex; justify-content: space-between; align-items: center; padding: 12px 15px; background: ${isSelected ? 'rgba(10, 132, 255, 0.15)' : 'rgba(255,255,255,0.05)'}; border: none; border-radius: 12px; margin-bottom: 8px; cursor: pointer; transition: all 0.2s ease;`;
        
        const qName = (v.quality || "720") + "p";
        const estSize = (parseInt(v.quality) || 720) >= 1080 ? "~850 MB" : (parseInt(v.quality) || 720) >= 720 ? "~450 MB" : "~200 MB";

        row.innerHTML = `
            <div>
                <div style="color: #fff; font-weight: 600; font-size: 15px;">${qName}</div>
                <div style="color: #8E8E93; font-size: 12px; margin-top: 2px;">${estSize}</div>
            </div>
            <div class="quality-radio ${isSelected ? 'active' : ''}" style="width: 28px; height: 28px; border-radius: 8px; border: none; display: flex; align-items: center; justify-content: center; background: ${isSelected ? '#0A84FF' : 'rgba(255,255,255,0.06)'}; transition: all 0.2s ease;">
                ${isSelected ? '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="3" stroke="#fff" style="width:14px;height:14px;"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>' : ''}
            </div>
        `;

        row.addEventListener("click", () => {
            selectedVideo = v;
            list.querySelectorAll(".quality-choice-row").forEach(el => {
                el.style.background = "rgba(255,255,255,0.05)";
                el.style.border = "none";
            });
            list.querySelectorAll(".quality-radio").forEach(el => {
                el.classList.remove("active");
                el.style.background = "rgba(255,255,255,0.06)";
                el.style.border = "none";
                el.innerHTML = "";
            });
            row.style.background = "rgba(10, 132, 255, 0.15)";
            row.style.border = "none";
            const radio = row.querySelector(".quality-radio");
            radio.classList.add("active");
            radio.style.background = "#0A84FF";
            radio.style.border = "none";
            radio.innerHTML = '<svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="3" stroke="#fff" style="width:14px;height:14px;"><path stroke-linecap="round" stroke-linejoin="round" d="M4.5 12.75l6 6 9-13.5" /></svg>';
        });

        list.appendChild(row);
    });

    overlay.classList.add("active");

    const handleConfirm = () => {
        overlay.classList.remove("active");
        if (rememberCheckbox && rememberCheckbox.checked) {
            localStorage.setItem("remember_download_quality", "true");
            localStorage.setItem("preferred_download_quality", selectedVideo.quality);
        } else {
            localStorage.removeItem("remember_download_quality");
        }
        cleanup();
        callback(selectedVideo);
    };

    const handleClose = () => {
        overlay.classList.remove("active");
        cleanup();
        callback(null);
    };

    const cleanup = () => {
        confirmBtn.removeEventListener("click", handleConfirm);
        closeBtn.removeEventListener("click", handleClose);
    };

    confirmBtn.addEventListener("click", handleConfirm);
    closeBtn.addEventListener("click", handleClose);
}

async function downloadEpisode(ep, showTitle, seasonTitle, preselectedQuality = null) {
    if (!ep || !ep.id) return;
    
    const existing = downloadManager.items.get(String(ep.id));
    if (existing) {
        if (existing.status === "completed") {
            showToast("الحلقة محملة مسبقاً");
            return;
        } else if (existing.status === "paused" || existing.status === "failed") {
            downloadManager.resume(ep.id);
            showToast("تم استئناف التحميل");
            return;
        } else {
            showToast("التحميل قيد التقدم");
            return;
        }
    }

    try {
        let chosenQuality = preselectedQuality;
        if (!chosenQuality && localStorage.getItem("remember_download_quality") === "true") {
            chosenQuality = localStorage.getItem("preferred_download_quality");
        }
        if (!chosenQuality) {
            const data = await fetchEpisodeDataWithRetry(ep.id);
            if (data && data.videos && data.videos.length > 0) {
                const chosen = await new Promise((resolve) => {
                    promptQualitySelection(data.videos, (v) => resolve(v));
                });
                if (!chosen) return;
                chosenQuality = chosen.quality;
            } else {
                chosenQuality = "720";
            }
        }

        const rawTitle = cleanEpisodeTitle(ep.title || "حلقة");
        const cleanTitle = rawTitle.replace(/\.mp4$/i, "").trim();
        const safeShowTitle = downloadManager.sanitize(showTitle || "Movie");
        const safeSeasonTitle = downloadManager.sanitize(seasonTitle || "Season 1");
        const folder = showTitle ? ("Series/" + safeShowTitle + "/" + safeSeasonTitle) : "Movies";
        const filename = downloadManager.sanitize(cleanTitle) + ".mp4";
        const titleForUI = showTitle ? (showTitle + " - " + (seasonTitle ? seasonTitle + " - " : "") + cleanTitle) : cleanTitle;
        const posterUrl = (typeof currentItem !== "undefined" && currentItem && currentItem.style && currentItem.style.image)
            ? currentItem.style.image
            : (typeof currentItem !== "undefined" && currentItem && currentItem.image)
                ? currentItem.image
                : (ep && ep.image) ? ep.image : "";

        if (posterUrl) {
            try { localStorage.setItem("slate_download_poster_" + ep.id, posterUrl); } catch (e) {}
        }

        const itemObj = {
            id: String(ep.id),
            title: titleForUI,
            folder: folder,
            filename: filename,
            quality: (chosenQuality ? String(chosenQuality).replace(/p$/, "") : "720") + "p",
            poster: posterUrl,
            status: "queued",
            progress: 0,
            downloadedBytes: 0,
            totalBytes: 0,
            subUrl: "",
            createdAt: Date.now()
        };

        downloadManager.items.set(String(ep.id), itemObj);
        downloadManager.renderFullList();
        showToast(`بدأ تحميل ${cleanTitle}`);

        if (window.AndroidNative && window.AndroidNative.enqueueBatchDownloads) {
            window.AndroidNative.enqueueBatchDownloads(JSON.stringify([itemObj]));
        }

        downloadManager.processQueue();
    } catch (e) {
        console.error("Failed to queue episode", ep.id, e);
        showToast("فشل تجهيز التحميل");
    }
}

async function downloadSeason(episodes, showTitle, seasonTitle) {
    const seriesKey = `series_${showTitle}_${seasonTitle}`;
    if (downloadManager.seriesLocks.has(seriesKey)) {
        showToast("جاري التجهيز...");
        return;
    }

    downloadManager.seriesLocks.add(seriesKey);

    try {
        const toDownload = episodes.filter(ep => {
            const existing = downloadManager.items.get(String(ep.id));
            return !existing || (existing.status !== "completed" && existing.status !== "downloading" && existing.status !== "queued");
        });

        if (toDownload.length === 0) {
            showToast("جميع حلقات الموسم محملة مسبقاً");
            return;
        }

        let preselectedQuality = null;
        if (localStorage.getItem("remember_download_quality") === "true") {
            preselectedQuality = localStorage.getItem("preferred_download_quality");
        }
        if (!preselectedQuality) {
            try {
                const firstData = await fetchEpisodeDataWithRetry(toDownload[0].id);
                if (firstData && firstData.videos && firstData.videos.length > 0) {
                    const chosen = await new Promise((resolve) => {
                        promptQualitySelection(firstData.videos, (v) => resolve(v));
                    });
                    if (!chosen) return;
                    preselectedQuality = chosen.quality;
                }
            } catch (e) {}
        }

        const safeShowTitle = downloadManager.sanitize(showTitle || "Series");
        const safeSeasonTitle = downloadManager.sanitize(seasonTitle || "Season 1");
        const folder = "Series/" + safeShowTitle + "/" + safeSeasonTitle;
        const now = Date.now();
        const batchEntities = [];

        toDownload.forEach((ep, idx) => {
            const rawTitle = cleanEpisodeTitle(ep.title || `حلقة ${idx + 1}`);
            const cleanTitle = rawTitle.replace(/\.mp4$/i, "").trim();
            const filename = downloadManager.sanitize(cleanTitle) + ".mp4";
            const titleForUI = showTitle + " - " + (seasonTitle ? seasonTitle + " - " : "") + cleanTitle;
            const epPoster = (typeof currentItem !== "undefined" && currentItem && currentItem.style && currentItem.style.image)
                ? currentItem.style.image
                : (typeof currentItem !== "undefined" && currentItem && currentItem.image)
                    ? currentItem.image
                    : (ep && ep.image) ? ep.image : "";

            if (epPoster) {
                try { localStorage.setItem("slate_download_poster_" + ep.id, epPoster); } catch (e) {}
            }

            const itemObj = {
                id: String(ep.id),
                title: titleForUI,
                folder: folder,
                filename: filename,
                quality: (preselectedQuality ? String(preselectedQuality).replace(/p$/, "") : "720") + "p",
                poster: epPoster,
                status: "queued",
                progress: 0,
                downloadedBytes: 0,
                totalBytes: 0,
                subUrl: "",
                createdAt: now + idx
            };

            downloadManager.items.set(String(ep.id), itemObj);
            batchEntities.push(itemObj);
        });

        // Immediately display ALL episodes in ongoing downloads!
        downloadManager.renderFullList();
        showToast(`تمت إضافة ${toDownload.length} حلقة إلى قائمة التحميل`);

        // Save batch to native Room DB
        if (window.AndroidNative && window.AndroidNative.enqueueBatchDownloads) {
            window.AndroidNative.enqueueBatchDownloads(JSON.stringify(batchEntities));
        }

        // Trigger queue execution
        downloadManager.processQueue();
    } finally {
        setTimeout(() => {
            downloadManager.seriesLocks.delete(seriesKey);
        }, 1500);
    }
}

async function downloadMovie(movieItem) {
    if (!movieItem) return;
    const movieId = movieItem.episode_id || movieItem.id;
    if (!movieId) return;

    if (downloadManager.isActionLocked(`movie_${movieId}`)) {
        showToast("لحظة...");
        return;
    }

    const existing = downloadManager.items.get(movieId);
    if (existing) {
        if (existing.status === "completed") {
            showToast("الفيلم محمل مسبقاً");
            return;
        } else {
            showToast("التحميل قيد التقدم");
            return;
        }
    }

    try {
        showToast("جاري التجهيز...");
        const res = await fetch("/files?ep_id=" + movieId);
        const data = await res.json();
        if (data.videos && data.videos.length > 0) {
            const chosenVideo = await new Promise((resolve) => {
                promptQualitySelection(data.videos, (v) => resolve(v));
            });
            if (!chosenVideo) return;

            let videoUrl = chosenVideo.url || "";
            if (videoUrl && !videoUrl.startsWith("http://") && !videoUrl.startsWith("https://")) {
                videoUrl = "https://cinema.albox.co" + (videoUrl.startsWith("/") ? "" : "/") + videoUrl;
            }
            const qualityName = (chosenVideo.quality || "720") + "p";
            const folder = "Movies";
            const rawTitle = (movieItem.title || "Movie").replace(/\.mp4$/i, "").trim();
            const filename = downloadManager.sanitize(rawTitle) + ".mp4";
            const subUrl = (data.subtitles && data.subtitles.length > 0 && data.subtitles[0].vtt) ? data.subtitles[0].vtt : "";
            const posterUrl = (movieItem && movieItem.style && movieItem.style.image)
                ? movieItem.style.image
                : (movieItem && movieItem.image)
                    ? movieItem.image
                    : (typeof currentItem !== "undefined" && currentItem && currentItem.style && currentItem.style.image)
                        ? currentItem.style.image
                        : "";

            if (window.AndroidNative && window.AndroidNative.startDownloadWithQuality) {
                window.AndroidNative.startDownloadWithQuality(String(movieId), String(videoUrl), String(movieItem.title), String(folder), String(filename), String(subUrl || ""), String(qualityName || "1080p"), 0, String(posterUrl || ""));
                showToast("بدأ التحميل");
            } else if (window.AndroidNative && window.AndroidNative.startDownload) {
                window.AndroidNative.startDownload(String(movieId), String(videoUrl), String(movieItem.title), String(folder), String(filename), String(subUrl || ""));
                showToast("بدأ التحميل");
            }
        } else {
            showToast("لا يوجد رابط متاح");
        }
    } catch (e) {
        console.error("Failed to download movie", e);
        showToast("فشل بدء التحميل");
    }
}

let currentSeasonsModalItem = null;

async function openSeasonsDownloadModal(showItem) {
    if (!showItem) return;
    currentSeasonsModalItem = showItem;

    const overlay = document.getElementById("seasonsDownloadOverlay");
    const subtitle = document.getElementById("seasonsModalSubtitle");
    const list = document.getElementById("seasonsModalList");
    
    if (!overlay || !list) return;

    subtitle.textContent = showItem.title || "اختر طريقة التحميل";
    list.innerHTML = '<div style="color:#8E8E93;padding:24px;text-align:center;font-size:13px;font-family:\'Readex Pro\'">جاري تجهيز المواسم...</div>';
    overlay.classList.add("active");

    let seasons = showItem.seasons ? [...showItem.seasons] : [];
    if (seasons.length === 0 && showItem.id) {
        try {
            const res = await fetch("/details?id=" + showItem.id);
            const data = await res.json();
            (data.sections || []).forEach(sec => {
                (sec.data || []).forEach(item => {
                    if (item.type === "season" && !seasons.some(s => s.id === item.id)) {
                        seasons.push(item);
                    }
                });
            });
            showItem.seasons = seasons;
        } catch (e) {
            console.error("Failed to load seasons for modal", e);
        }
    }

    if (seasons.length === 0) {
        seasons = [{ id: "s1", title: "الموسم 1" }];
    }

    list.innerHTML = "";
    seasons.forEach((season, idx) => {
        const card = document.createElement("div");
        card.className = "season-download-card ios-glow";
        const title = season.title || `الموسم ${idx + 1}`;
        let seasonStatusText = "جاهز للتحميل";
        let seasonStatusClass = "not-downloaded";

        card.innerHTML = `
            <div class="season-card-info">
                <div class="season-card-title">${title}</div>
                <div class="season-card-status ${seasonStatusClass}">${seasonStatusText}</div>
            </div>
            <button class="season-action-btn ios-glow" title="تحميل ${title}">
                <svg xmlns="http://www.w3.org/2000/svg" fill="none" viewBox="0 0 24 24" stroke-width="2" stroke="currentColor">
                    <path stroke-linecap="round" stroke-linejoin="round" d="M3 16.5v2.25A2.25 2.25 0 005.25 21h13.5A2.25 2.25 0 0021 18.75V16.5M16.5 12L12 16.5m0 0L7.5 12m4.5 4.5V3" />
                </svg>
            </button>
        `;

        card.querySelector(".season-action-btn").addEventListener("click", async () => {
            closeSeasonsDownloadModal();
            showToast(`جاري تجهيز ${title}...`);
            try {
                const res = await fetch("/details?id=" + showItem.id + "&season_id=" + season.id);
                const data = await res.json();
                let eps = [];
                (data.sections || []).forEach(sec => {
                    (sec.data || []).forEach(item => {
                        if (item.type === "episode") eps.push(item);
                    });
                });
                if (eps.length > 0) {
                    await downloadSeason(eps, showItem.title, title);
                } else {
                    showToast("لا توجد حلقات في هذا الموسم");
                }
            } catch (e) {
                console.error("Failed to load episodes for season", e);
                showToast("خطأ في جلب حلقات الموسم");
            }
        });

        list.appendChild(card);
    });
}

function closeSeasonsDownloadModal() {
    const overlay = document.getElementById("seasonsDownloadOverlay");
    if (overlay) overlay.classList.remove("active");
}

const seasonsCloseBtn = document.getElementById("seasonsModalCloseBtn");
if (seasonsCloseBtn) {
    seasonsCloseBtn.addEventListener("click", closeSeasonsDownloadModal);
}

const seasonsOverlayEl = document.getElementById("seasonsDownloadOverlay");
if (seasonsOverlayEl) {
    seasonsOverlayEl.addEventListener("click", (e) => {
        if (e.target === seasonsOverlayEl) {
            closeSeasonsDownloadModal();
        }
    });
}

const downloadAllSeasonsBtn = document.getElementById("downloadAllSeasonsBtn");
if (downloadAllSeasonsBtn) {
    downloadAllSeasonsBtn.addEventListener("click", async () => {
        closeSeasonsDownloadModal();
        if (!currentSeasonsModalItem) return;
        
        const show = currentSeasonsModalItem;
        let seasons = show.seasons || [];
        if (seasons.length === 0 && show.id) {
            try {
                const res = await fetch("/details?id=" + show.id);
                const data = await res.json();
                (data.sections || []).forEach(sec => {
                    (sec.data || []).forEach(item => {
                        if (item.type === "season" && !seasons.some(s => s.id === item.id)) {
                            seasons.push(item);
                        }
                    });
                });
            } catch (e) {
                console.error("Failed to fetch seasons for download all", e);
            }
        }

        if (seasons.length === 0) {
            seasons = [{ id: "s1", title: "الموسم 1" }];
        }

        showToast(`جاري تجهيز مواسم "${show.title}" للتحميل...`);
        let allEpisodesWithMeta = [];
        for (let sIdx = 0; sIdx < seasons.length; sIdx++) {
            const season = seasons[sIdx];
            const sTitle = season.title || `الموسم ${sIdx + 1}`;
            try {
                const res = await fetch("/details?id=" + show.id + "&season_id=" + season.id);
                const data = await res.json();
                let eps = [];
                (data.sections || []).forEach(sec => {
                    (sec.data || []).forEach(item => {
                        if (item.type === "episode") eps.push(item);
                    });
                });
                eps.forEach((ep, epIdx) => {
                    allEpisodesWithMeta.push({
                        ep: ep,
                        seasonNum: sIdx + 1,
                        seasonTitle: sTitle,
                        epNum: epIdx + 1
                    });
                });
            } catch (e) {}
        }

        if (allEpisodesWithMeta.length === 0) {
            showToast("لا توجد حلقات متاحة للتحميل");
            return;
        }

        allEpisodesWithMeta.sort((a, b) => {
            if (a.seasonNum !== b.seasonNum) return a.seasonNum - b.seasonNum;
            return a.epNum - b.epNum;
        });

        let preselectedQuality = null;
        if (localStorage.getItem("remember_download_quality") === "true") {
            preselectedQuality = localStorage.getItem("preferred_download_quality");
        }
        if (!preselectedQuality) {
            try {
                const firstData = await fetchEpisodeDataWithRetry(allEpisodesWithMeta[0].ep.id);
                if (firstData && firstData.videos && firstData.videos.length > 0) {
                    const chosen = await new Promise((resolve) => {
                        promptQualitySelection(firstData.videos, (v) => resolve(v));
                    });
                    if (!chosen) return;
                    preselectedQuality = chosen.quality;
                }
            } catch (e) {}
        }

        const safeShowTitle = downloadManager.sanitize(show.title || "Series");
        const now = Date.now();
        const batchEntities = [];
        let addedCount = 0;

        for (let i = 0; i < allEpisodesWithMeta.length; i++) {
            const itemMeta = allEpisodesWithMeta[i];
            const ep = itemMeta.ep;
            const existing = downloadManager.items.get(String(ep.id));
            if (existing && (existing.status === "completed" || existing.status === "downloading" || existing.status === "queued")) {
                continue;
            }

            const safeSeasonTitle = downloadManager.sanitize(itemMeta.seasonTitle || "Season 1");
            const folder = "Series/" + safeShowTitle + "/" + safeSeasonTitle;
            const rawTitle = cleanEpisodeTitle(ep.title || `حلقة ${itemMeta.epNum || (i + 1)}`);
            const cleanTitle = rawTitle.replace(/\.mp4$/i, "").trim();
            const filename = downloadManager.sanitize(cleanTitle) + ".mp4";
            const titleForUI = (show.title ? show.title + " - " : "") + (itemMeta.seasonTitle ? itemMeta.seasonTitle + " - " : "") + cleanTitle;
            const epPoster = (show.style && show.style.image) ? show.style.image : (show.image || ep.image || "");

            if (epPoster) {
                try { localStorage.setItem("slate_download_poster_" + ep.id, epPoster); } catch (e) {}
            }

            const itemObj = {
                id: String(ep.id),
                title: titleForUI,
                folder: folder,
                filename: filename,
                quality: (preselectedQuality ? String(preselectedQuality).replace(/p$/, "") : "720") + "p",
                poster: epPoster,
                status: "queued",
                progress: 0,
                downloadedBytes: 0,
                totalBytes: 0,
                subUrl: "",
                createdAt: now + i
            };

            downloadManager.items.set(String(ep.id), itemObj);
            batchEntities.push(itemObj);
            addedCount++;
        }

        if (batchEntities.length === 0) {
            showToast("جميع حلقات المسلسل محملة مسبقاً");
            return;
        }

        // Immediately show all episodes in ongoing downloads
        downloadManager.renderFullList();
        showToast(`تمت إضافة ${addedCount} حلقة إلى قائمة التحميل`);

        // Persist batch into native Room DB
        if (window.AndroidNative && window.AndroidNative.enqueueBatchDownloads) {
            window.AndroidNative.enqueueBatchDownloads(JSON.stringify(batchEntities));
        }

        // Trigger queue processor
        downloadManager.processQueue();
    });
}

const batteryOptBanner = document.getElementById("batteryOptBanner");
if (batteryOptBanner) {
    batteryOptBanner.addEventListener("click", () => {
        if (window.AndroidNative && window.AndroidNative.requestIgnoreBatteryOptimizations) {
            window.AndroidNative.requestIgnoreBatteryOptimizations();
            showToast("يرجى اختيار 'عدم التحسين' أو 'السماح بالخلفية'");
        } else {
            showToast("التحميل بالخلفية مفعل ومحسن");
        }
    });
}

window.addEventListener("focus", () => {
    try {
        if (window.AndroidNative && window.AndroidNative.syncDownloads) {
            window.AndroidNative.syncDownloads();
        } else if (window.AndroidNative && window.AndroidNative.rescanLocalDownloads) {
            window.AndroidNative.rescanLocalDownloads();
        }
        if (typeof downloadManager !== "undefined") {
            downloadManager.checkBatteryStatus();
            downloadManager.refreshWithVerification(false);
        }
        updateEpisodesListProgress();
    } catch(e) {}
});

document.addEventListener("visibilitychange", () => {
    if (!document.hidden && document.visibilityState === "visible") {
        try {
            if (window.AndroidNative && window.AndroidNative.syncDownloads) {
                window.AndroidNative.syncDownloads();
            } else if (window.AndroidNative && window.AndroidNative.rescanLocalDownloads) {
                window.AndroidNative.rescanLocalDownloads();
            }
            if (typeof downloadManager !== "undefined") {
                downloadManager.checkBatteryStatus();
                downloadManager.refreshWithVerification(false);
            }
            updateEpisodesListProgress();
        } catch(e) {}
    }
});

window.onDownloadsSynced = function(list) {
    if (typeof downloadManager !== "undefined" && downloadManager) {
        downloadManager.setAllDownloads(list);
    }
    try {
        updateEpisodesListProgress();
    } catch(e) {}
};

window.openDownloadsScreen = function() {
    document.body.classList.add("downloads-open");
    const dlScroll = document.getElementById("downloadsScrollContainer");
    if (dlScroll) dlScroll.scrollTop = 0;
    if (window.AndroidNative && window.AndroidNative.syncDownloads) {
        try { window.AndroidNative.syncDownloads(); } catch (e) {}
    } else if (window.AndroidNative && window.AndroidNative.rescanLocalDownloads) {
        try { window.AndroidNative.rescanLocalDownloads(); } catch (e) {}
    }
    if (typeof downloadManager !== "undefined") {
        downloadManager.refreshWithVerification(true);
    }
};

document.getElementById("downloadsMenuBtn").addEventListener("click", () => {
    window.openDownloadsScreen();
});

document.getElementById("downloadsBackBtn").addEventListener("click", () => {
    document.body.classList.remove("downloads-open");
});

document.getElementById("tabActive").addEventListener("click", () => {
    downloadManager.userSelectedTab = true;
    document.getElementById("tabActive").classList.add("active");
    document.getElementById("tabCompleted").classList.remove("active");
    downloadManager.currentTab = "active";
    downloadManager.renderFullList();
});

document.getElementById("tabCompleted").addEventListener("click", () => {
    downloadManager.userSelectedTab = true;
    document.getElementById("tabActive").classList.remove("active");
    document.getElementById("tabCompleted").classList.add("active");
    downloadManager.currentTab = "completed";
    downloadManager.refreshWithVerification(true);
});

document.getElementById("downloadDetailBtn").addEventListener("click", () => {
    if (!currentItem) return;
    if (downloadManager.isActionLocked("detail_download_btn")) {
        showToast("لحظة...");
        return;
    }

    if (currentItem.type === "MOVIE") {
        downloadMovie(currentItem);
    } else {
        openSeasonsDownloadModal(currentItem);
    }
});

if (typeof downloadPlayerBtn !== "undefined" && downloadPlayerBtn) {
    downloadPlayerBtn.addEventListener("click", () => {
        if (!currentPlayingEpId) return;
        if (downloadManager.isActionLocked("player_download_btn")) {
            showToast("لحظة...");
            return;
        }
        
        const activeTitle = playerTitle.textContent;
        if (currentItem && currentItem.type === "MOVIE") {
            downloadMovie(currentItem);
        } else {
            const ep = { id: currentPlayingEpId, title: activeTitle };
            downloadEpisode(ep, currentItem ? currentItem.title : "مسلسل", currentPlayingSeasonTitle);
        }
    });
}

window.openDownloadsScreen = function() {
    document.body.classList.add("downloads-open");
    const dlScroll = document.getElementById("downloadsScrollContainer");
    if (dlScroll) dlScroll.scrollTop = 0;
    if (typeof downloadManager !== "undefined") {
        downloadManager.refreshWithVerification(true);
    }
};

const downloadedSeriesCloseBtn = document.getElementById("downloadedSeriesCloseBtn");
const downloadedSeriesOverlay = document.getElementById("downloadedSeriesOverlay");
if (downloadedSeriesCloseBtn) {
    downloadedSeriesCloseBtn.addEventListener("click", () => {
        downloadManager.closeSeriesModal();
    });
}
if (downloadedSeriesOverlay) {
    downloadedSeriesOverlay.addEventListener("click", (e) => {
        if (e.target === downloadedSeriesOverlay) {
            downloadManager.closeSeriesModal();
        }
    });
}

window.handleAndroidBack = function() {
    if (playerScreen && playerScreen.classList.contains("active")) {
        if (isPlayerLocked) {
            showToast("المشغل مقفل - اضغط مطولاً لفتح القفل");
            return true;
        }
        closePlayer();
        return true;
    }
    const downloadedSeriesOverlayEl = document.getElementById("downloadedSeriesOverlay");
    if (downloadedSeriesOverlayEl && downloadedSeriesOverlayEl.classList.contains("active")) {
        downloadManager.closeSeriesModal();
        return true;
    }
    const seasonsOverlay = document.getElementById("seasonsDownloadOverlay");
    if (seasonsOverlay && seasonsOverlay.classList.contains("active")) {
        closeSeasonsDownloadModal();
        return true;
    }
    const confirmOverlay = document.getElementById("confirmModalOverlay");
    if (confirmOverlay && confirmOverlay.classList.contains("active")) {
        confirmOverlay.classList.remove("active");
        return true;
    }
    const modalOverlay = document.getElementById("modalOverlay");
    if (modalOverlay && modalOverlay.classList.contains("active")) {
        modalOverlay.classList.remove("active");
        return true;
    }
    if (document.body.classList.contains("eps-open")) {
        document.body.classList.remove("eps-open");
        return true;
    }
    if (document.body.classList.contains("downloads-open")) {
        document.body.classList.remove("downloads-open");
        return true;
    }
    if (document.body.classList.contains("details-open")) {
        document.body.classList.remove("details-open");
        return true;
    }
    if (document.body.classList.contains("list-open")) {
        document.body.classList.remove("list-open");
        return true;
    }
    if (searchResults && searchResults.classList.contains("active")) {
        searchResults.classList.remove("active");
        return true;
    }
    return false;
};

setTimeout(() => downloadManager.init(), 1000);
