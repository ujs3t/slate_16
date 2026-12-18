(function() {
    window.CapacitorHttp = {
        get: function(options) {
            return new Promise((resolve, reject) => {
                const url = options.url;
                const headers = options.headers || {};
                const callId = 'req_' + Math.random().toString(36).substr(2, 9) + '_' + Date.now();

                if (!window.__nativeHttpCallbacks) {
                    window.__nativeHttpCallbacks = {};
                }

                const timeout = setTimeout(() => {
                    if (window.__nativeHttpCallbacks[callId]) {
                        delete window.__nativeHttpCallbacks[callId];
                        reject(new Error("الخدمة غير متوفرة في منطقتك. يجب أن تكون داخل العراق."));
                    }
                }, 10000);

                window.__nativeHttpCallbacks[callId] = function(success, status, data, error) {
                    clearTimeout(timeout);
                    delete window.__nativeHttpCallbacks[callId];
                    if (success) {
                        try {
                            const parsed = (typeof data === 'string') ? JSON.parse(data) : data;
                            resolve({ status: status, data: parsed });
                        } catch (e) {
                            resolve({ status: status, data: data });
                        }
                    } else {
                        reject(new Error(error || "الخدمة غير متوفرة في منطقتك. يجب أن تكون داخل العراق."));
                    }
                };

                if (window.AndroidNative && window.AndroidNative.httpGet) {
                    window.AndroidNative.httpGet(callId, url, JSON.stringify(headers));
                } else {
                    const controller = new AbortController();
                    const fetchTimeout = setTimeout(() => controller.abort(), 10000);
                    fetch(url, { headers: { ...headers, "User-Agent": "Mozilla/5.0" }, signal: controller.signal })
                        .then(r => r.json())
                        .then(d => {
                            clearTimeout(fetchTimeout);
                            resolve({ status: 200, data: d });
                        })
                        .catch(err => {
                            clearTimeout(fetchTimeout);
                            reject(new Error("الخدمة غير متوفرة في منطقتك. يجب أن تكون داخل العراق."));
                        });
                }
            });
        }
    };

    window.__nativeHttpCallback = function(callId, success, status, data, error) {
        if (window.__nativeHttpCallbacks && window.__nativeHttpCallbacks[callId]) {
            window.__nativeHttpCallbacks[callId](success, status, data, error);
        }
    };

    const originalFetch = window.fetch;
    window.fetch = async function(url, options) {
        if (typeof url === 'string') {
            let directUrl = url;
            let isAlbox = false;
            let isSubtitle = false;

            if (url.startsWith('/search')) {
                const query = new URLSearchParams(url.split('?')[1] || '').get('term') || '';
                directUrl = `https://cinema.albox.co/api/v4/search?term=${encodeURIComponent(query)}&page_number=1&page_size=10`;
                isAlbox = true;
            } else if (url.startsWith('/details')) {
                const params = new URLSearchParams(url.split('?')[1] || '');
                const showId = params.get('id') || '';
                const seasonId = params.get('season_id');
                directUrl = `https://cinema.albox.co/api/v4/shows/shows/dynamic/${showId}`;
                if (seasonId) directUrl += `?season_id=${seasonId}`;
                isAlbox = true;
            } else if (url.startsWith('/files')) {
                const epId = new URLSearchParams(url.split('?')[1] || '').get('ep_id') || '';
                directUrl = `https://cinema.albox.co/api/v4/shows/episodes/${epId}/files`;
                isAlbox = true;
            } else if (url.startsWith('/subtitle')) {
                const subUrl = new URLSearchParams(url.split('?')[1] || '').get('url') || '';
                directUrl = decodeURIComponent(subUrl);
                isSubtitle = true;
            } else if (url.includes('cinema.albox.co')) {
                isAlbox = true;
            }

            if (isAlbox || isSubtitle) {
                try {
                    const res = await window.CapacitorHttp.get({
                        url: directUrl,
                        headers: { "User-Agent": "Mozilla/5.0" }
                    });
                    let responseData = res.data;
                    if (typeof responseData === 'string' && !isSubtitle) {
                        try { responseData = JSON.parse(responseData); } catch (e) {}
                    }
                    if (responseData && typeof responseData === 'object') {
                        if (Array.isArray(responseData.videos)) {
                            responseData.videos.forEach(v => {
                                if (v && v.url && !v.url.startsWith("http://") && !v.url.startsWith("https://")) {
                                    v.url = "https://cinema.albox.co" + (v.url.startsWith("/") ? "" : "/") + v.url;
                                }
                            });
                        }
                        if (Array.isArray(responseData.subtitles)) {
                            responseData.subtitles.forEach(s => {
                                if (s && s.vtt && !s.vtt.startsWith("http://") && !s.vtt.startsWith("https://")) {
                                    s.vtt = "https://cinema.albox.co" + (s.vtt.startsWith("/") ? "" : "/") + s.vtt;
                                }
                            });
                        }
                    }
                    const responseText = (typeof responseData === 'string') ? responseData : JSON.stringify(responseData);
                    return {
                        ok: res.status >= 200 && res.status < 300,
                        status: res.status,
                        json: async () => (typeof responseData === 'object' ? responseData : JSON.parse(responseText)),
                        text: async () => responseText,
                        blob: async () => new Blob([responseText], { type: isSubtitle ? 'text/vtt' : 'application/json' })
                    };
                } catch (err) {
                    showRegionErrorToast("الخدمة غير متوفرة في منطقتك. يجب أن تكون داخل العراق.");
                    throw err;
                }
            }
        }
        return originalFetch.apply(this, arguments);
    };

    function showRegionErrorToast(msg) {
        let toast = document.getElementById('region-error-toast');
        if (!toast) {
            toast = document.createElement('div');
            toast.id = 'region-error-toast';
            toast.style.cssText = 'position:fixed;bottom:30px;left:50%;transform:translateX(-50%);background:#FF3B30;color:#fff;padding:12px 24px;border-radius:25px;font-size:14px;font-weight:600;z-index:9999;box-shadow:0 4px 15px rgba(0,0,0,0.5);text-align:center;max-width:90%;font-family:inherit;transition:opacity 0.3s;pointer-events:none;';
            document.body.appendChild(toast);
        }
        toast.textContent = msg;
        toast.style.opacity = '1';
        clearTimeout(window.__toastTimer);
        window.__toastTimer = setTimeout(() => {
            if (toast) toast.style.opacity = '0';
        }, 4000);
    }

    window.handleAndroidBack = function() {
        const playerScreen = document.getElementById('player-screen');
        if (playerScreen && playerScreen.classList.contains('active')) {
            const closeBtn = document.getElementById('closePlayerBtn');
            if (closeBtn) closeBtn.click();
            return true;
        }

        const modalOverlay = document.getElementById('modalOverlay');
        if (modalOverlay && modalOverlay.classList.contains('active')) {
            modalOverlay.classList.remove('active');
            return true;
        }

        if (document.body.classList.contains('eps-open')) {
            document.body.classList.remove('eps-open');
            return true;
        }

        if (document.body.classList.contains('downloads-open')) {
            document.body.classList.remove('downloads-open');
            return true;
        }

        if (document.body.classList.contains('details-open')) {
            document.body.classList.remove('details-open');
            return true;
        }

        if (document.body.classList.contains('list-open')) {
            document.body.classList.remove('list-open');
            return true;
        }

        const searchResults = document.getElementById('searchResults');
        const searchInput = document.getElementById('searchInput');
        if (searchResults && searchResults.classList.contains('active')) {
            searchResults.classList.remove('active');
            if (searchInput) searchInput.blur();
            return true;
        }

        return false;
    };
})();
