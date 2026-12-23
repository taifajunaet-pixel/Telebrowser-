package com.example.browser

object MediaInspectorScript {
    /**
     * Read-only DOM inspector that extracts playing/active media elements,
     * downloadable links, and large images while flagging DRM/blob/MSE sources.
     */
    const val INSPECT_JS = """
        (function() {
            try {
                var results = [];
                var seen = {};
                var pageTitle = document.title || '';
                var pageUrl = location.href || '';

                function addItem(url, title, type, mime, isActive, isPlaying, isDrmOrBlob, reason, thumb) {
                    if (!url || typeof url !== 'string') return;
                    var clean = url.trim();
                    if (!clean || clean.indexOf('javascript:') === 0) return;
                    if (seen[clean]) {
                        if (isPlaying || isActive) {
                            for (var i = 0; i < results.length; i++) {
                                if (results[i].url === clean) {
                                    results[i].isActive = results[i].isActive || isActive;
                                    results[i].isPlaying = results[i].isPlaying || isPlaying;
                                }
                            }
                        }
                        return;
                    }
                    seen[clean] = true;
                    results.push({
                        url: clean,
                        title: (title || '').trim().slice(0, 140),
                        mediaType: type,
                        mimeType: mime || '',
                        isActive: !!isActive,
                        isPlaying: !!isPlaying,
                        isDrmOrBlob: !!isDrmOrBlob,
                        reason: reason || '',
                        thumb: (thumb || '').trim(),
                        pageTitle: pageTitle.slice(0, 140),
                        pageUrl: pageUrl
                    });
                }

                // 1. Video elements
                var videos = document.querySelectorAll('video');
                videos.forEach(function(v, idx) {
                    var isPlaying = !v.paused && !v.ended && v.readyState >= 2;
                    var rect = v.getBoundingClientRect();
                    var isVisible = rect.width >= 100 && rect.height >= 60 && rect.bottom > 0 && rect.top < window.innerHeight;
                    var hasDrm = !!v.mediaKeys;
                    var src = v.currentSrc || v.src || '';
                    if (!src) {
                        var sEl = v.querySelector('source[src]');
                        if (sEl) src = sEl.src || sEl.getAttribute('src') || '';
                    }
                    if (!src) return;
                    var isBlob = src.indexOf('blob:') === 0;
                    var reason = '';
                    if (hasDrm) reason = 'DRM-protected video (EME mediaKeys active).';
                    else if (isBlob) reason = 'Browser blob:/MSE stream (segmented or protected player).';
                    var label = v.getAttribute('aria-label') || v.getAttribute('title') || (pageTitle ? pageTitle + ' — Video ' + (idx + 1) : 'Video ' + (idx + 1));
                    addItem(src, label, 'VIDEO', 'video/mp4', isPlaying || isVisible, isPlaying, hasDrm || isBlob, reason, v.poster || '');

                    // Also inspect child <source> URLs
                    var sources = v.querySelectorAll('source[src]');
                    sources.forEach(function(s) {
                        var sUrl = s.src || '';
                        if (sUrl && sUrl !== src) {
                            addItem(sUrl, label, 'VIDEO', s.type || 'video/mp4', isPlaying, isPlaying, sUrl.indexOf('blob:') === 0, '', v.poster || '');
                        }
                    });
                });

                // 2. Audio elements
                var audios = document.querySelectorAll('audio');
                audios.forEach(function(a, idx) {
                    var isPlaying = !a.paused && !a.ended;
                    var hasDrm = !!a.mediaKeys;
                    var src = a.currentSrc || a.src || '';
                    if (!src) {
                        var sEl = a.querySelector('source[src]');
                        if (sEl) src = sEl.src || '';
                    }
                    if (!src) return;
                    var isBlob = src.indexOf('blob:') === 0;
                    var label = a.getAttribute('aria-label') || a.getAttribute('title') || (pageTitle ? pageTitle + ' — Audio ' + (idx + 1) : 'Audio ' + (idx + 1));
                    addItem(src, label, 'AUDIO', 'audio/mpeg', isPlaying || true, isPlaying, hasDrm || isBlob, hasDrm ? 'DRM-protected audio.' : (isBlob ? 'Browser blob: audio stream.' : ''), '');
                });

                // 3. Downloadable anchor links
                var fileRegex = /\.(mp4|webm|mkv|mov|m4v|m3u8|mpd|mp3|wav|flac|ogg|m4a|aac|pdf|zip|rar|7z|epub|docx?|xlsx?|pptx?|csv|json|txt|png|jpe?g|webp|gif)(\?|#|$)/i;
                var anchors = document.querySelectorAll('a[href]');
                anchors.forEach(function(a) {
                    var href = a.href || '';
                    if (!href || href.indexOf('http') !== 0) return;
                    if (!fileRegex.test(href) && !a.hasAttribute('download')) return;
                    var lower = href.toLowerCase();
                    var type = 'DOCUMENT';
                    if (/\.(mp4|webm|mkv|mov|m4v|m3u8|mpd)(\?|#|$)/.test(lower)) type = 'VIDEO';
                    else if (/\.(mp3|wav|flac|ogg|m4a|aac)(\?|#|$)/.test(lower)) type = 'AUDIO';
                    else if (/\.(png|jpe?g|webp|gif)(\?|#|$)/.test(lower)) type = 'PHOTO';
                    var text = (a.innerText || a.getAttribute('download') || a.getAttribute('title') || '').trim();
                    if (!text) text = href.split('?')[0].split('/').pop() || 'Link';
                    addItem(href, text, type, '', false, false, false, '', type === 'PHOTO' ? href : '');
                });

                // 4. Prominent images (avoid tiny tracking pixels/icons)
                var imgs = document.querySelectorAll('img');
                var imgCount = 0;
                for (var j = 0; j < imgs.length && imgCount < 18; j++) {
                    var img = imgs[j];
                    var w = img.naturalWidth || img.width || 0;
                    var h = img.naturalHeight || img.height || 0;
                    if (w < 260 || h < 180) continue;
                    var imgSrc = img.currentSrc || img.src || '';
                    if (!imgSrc || imgSrc.indexOf('http') !== 0) continue;
                    var alt = img.alt || img.title || (pageTitle ? pageTitle + ' — Image' : 'Image');
                    addItem(imgSrc, alt, 'PHOTO', 'image/jpeg', false, false, false, '', imgSrc);
                    imgCount++;
                }

                // 5. Fallback og:video / og:image metadata if no media found
                if (results.length === 0) {
                    var ogVideo = document.querySelector('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"]');
                    if (ogVideo && ogVideo.content) {
                        addItem(ogVideo.content, pageTitle || 'Featured Video', 'VIDEO', 'video/mp4', true, false, false, '', '');
                    }
                    var ogImg = document.querySelector('meta[property="og:image"]');
                    if (ogImg && ogImg.content && ogImg.content.indexOf('http') === 0) {
                        addItem(ogImg.content, pageTitle || 'Page Preview', 'PHOTO', 'image/jpeg', false, false, false, '', ogImg.content);
                    }
                }

                return JSON.stringify(results.slice(0, 40));
            } catch (err) {
                return '[]';
            }
        })();
    """

    fun classifyNetworkMediaUrl(url: String): Pair<com.example.data.MediaType, String>? {
        val lower = url.substringBefore("?").substringBefore("#").lowercase()
        return when {
            lower.endsWith(".mp4") -> com.example.data.MediaType.VIDEO to "video/mp4"
            lower.endsWith(".webm") -> com.example.data.MediaType.VIDEO to "video/webm"
            lower.endsWith(".mov") -> com.example.data.MediaType.VIDEO to "video/quicktime"
            lower.endsWith(".m4v") -> com.example.data.MediaType.VIDEO to "video/x-m4v"
            lower.endsWith(".mkv") -> com.example.data.MediaType.VIDEO to "video/x-matroska"
            lower.endsWith(".m3u8") -> com.example.data.MediaType.VIDEO to "application/x-mpegURL"
            lower.endsWith(".mpd") -> com.example.data.MediaType.VIDEO to "application/dash+xml"
            lower.endsWith(".mp3") -> com.example.data.MediaType.AUDIO to "audio/mpeg"
            lower.endsWith(".m4a") -> com.example.data.MediaType.AUDIO to "audio/mp4"
            lower.endsWith(".wav") -> com.example.data.MediaType.AUDIO to "audio/wav"
            lower.endsWith(".flac") -> com.example.data.MediaType.AUDIO to "audio/flac"
            lower.endsWith(".ogg") -> com.example.data.MediaType.AUDIO to "audio/ogg"
            lower.endsWith(".pdf") -> com.example.data.MediaType.DOCUMENT to "application/pdf"
            lower.endsWith(".zip") -> com.example.data.MediaType.DOCUMENT to "application/zip"
            lower.endsWith(".epub") -> com.example.data.MediaType.DOCUMENT to "application/epub+zip"
            else -> null
        }
    }
}
