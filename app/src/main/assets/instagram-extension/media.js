void (() => {
    const postPath = /^\/(?:[\w.]+\/)?(p|reel|reels|tv)\/([\w-]{5,64})\/?$/;
    const origin = /^https:\/\/((www|m)\.)?instagram\.com$/;
    if (!origin.test(location.origin)) return;

    function mediaUrl(value, type) {
        if (typeof value !== 'string' || value.length > 4096) return null;
        try {
            const url = new URL(value);
            const allowedHost = /(^|\.)(cdninstagram\.com|fbcdn\.net)$/.test(url.hostname);
            // Vídeos: MP4 ou endereço assinado sem extensão; nunca segmentos de streaming (.m4s, .mpd).
            const extension = type === 'video' ? /(\.mp4|\/[^./]+)$/i : /\.(jpe?g|png|webp|avif|heic)$/i;
            const range = [...url.searchParams.keys()].some(key => /^(bytestart|byteend|range)$/i.test(key));
            return url.protocol === 'https:' && !url.port && !url.username && !url.password && !url.hash &&
                allowedHost && extension.test(url.pathname) && !range ? url.href : null;
        } catch {
            return null;
        }
    }

    function largest(candidates, field, type) {
        if (!Array.isArray(candidates)) return null;
        return candidates.filter(candidate => mediaUrl(candidate?.[field], type))
            .sort((a, b) => (b.width || b.config_width || 0) - (a.width || a.config_width || 0))[0]?.[field];
    }

    function mediaItem(item) {
        if (!item) return null;
        const thumbnail = mediaUrl(largest(item.image_versions2?.candidates, 'url', 'image') ||
            largest(item.display_resources, 'src', 'image') || item.display_url, 'image');
        const video = mediaUrl(largest(item.video_versions, 'url', 'video') || item.video_url, 'video');
        if (video) return { type: 'video', url: video, thumbnail };
        if (item.is_video || item.media_type === 2 || /Video/.test(item.__typename || '')) return null;
        return thumbnail ? { type: 'image', url: thumbnail } : null;
    }

    function readPost(blocks, code) {
        const canonical = code.slice(0, 11);
        const matchesCode = value => value === code || value === canonical;
        let best = [];
        for (const content of blocks) {
            if (!content.includes('"' + code + '"') && !content.includes('"' + canonical + '"')) continue;
            let root;
            try { root = JSON.parse(content); } catch { continue; }
            const queue = [root];
            for (let index = 0; index < queue.length && index < 50000; index++) {
                const node = queue[index];
                if (!node || typeof node !== 'object') continue;
                if (matchesCode(node.code) || matchesCode(node.shortcode)) {
                    const children = node.carousel_media || node.edge_sidecar_to_children?.edges?.map(edge => edge?.node);
                    const source = Array.isArray(children) && children.length ? children : [node];
                    const items = source.slice(0, 20).map(mediaItem).filter(Boolean);
                    if (items.length && items.length === source.length) return items;
                    if (items.length > best.length) best = items;
                }
                for (const child of Object.values(node)) {
                    if (queue.length >= 50000) break;
                    if (child && typeof child === 'object') queue.push(child);
                }
            }
        }
        return best;
    }

    function renderedMedia(code) {
        const articles = [...document.querySelectorAll('article')];
        const article = articles.find(candidate => [...candidate.querySelectorAll('a[href]')].some(link =>
            link.origin === location.origin && postPath.exec(link.pathname)?.[2] === code));
        if (!article) return [];
        const video = article.querySelector('video');
        if (video) {
            const url = mediaUrl(video.currentSrc, 'video');
            return url ? [{ type: 'video', url, thumbnail: mediaUrl(video.poster, 'image') }] : [];
        }
        return [...article.querySelectorAll('img')]
            .filter(image => image.clientWidth >= 180 && image.clientHeight >= 120 && !image.closest('header, footer'))
            .map(image => mediaUrl(image.currentSrc, 'image')).filter(Boolean)
            .map(url => ({ type: 'image', url }));
    }

    // O código do post (até 11 caracteres) é o id numérico da mídia em base 64 do Instagram.
    function mediaId(code) {
        const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
        let id = 0n;
        for (const char of code.slice(0, 11)) {
            const value = alphabet.indexOf(char);
            if (value < 0) return null;
            id = id * 64n + BigInt(value);
        }
        return id.toString();
    }

    function cookie(name) {
        const entry = document.cookie.split('; ').find(part => part.startsWith(name + '='));
        return entry ? decodeURIComponent(entry.slice(name.length + 1)) : null;
    }

    // Logado, a página do post não traz mais os dados no HTML: o site do Instagram busca a mídia
    // na própria API web com a sessão da conta. Faz a mesma consulta, só para o post aberto.
    async function fromApi(code) {
        const id = mediaId(code);
        if (!id) return [];
        const headers = { 'X-IG-App-ID': '936619743392459', 'X-Requested-With': 'XMLHttpRequest' };
        const csrf = cookie('csrftoken');
        if (csrf) headers['X-CSRFToken'] = csrf;
        try {
            const claim = sessionStorage.getItem('www-claim-v2');
            if (claim) headers['X-IG-WWW-Claim'] = claim;
        } catch {}
        try {
            const response = await content.fetch('/api/v1/media/' + id + '/info/', {
                credentials: 'same-origin', redirect: 'error', headers, signal: AbortSignal.timeout(8000),
            });
            if (!response.ok) return [];
            const item = (await response.json())?.items?.[0];
            if (!item) return [];
            const source = Array.isArray(item.carousel_media) && item.carousel_media.length ? item.carousel_media : [item];
            return source.slice(0, 20).map(mediaItem).filter(Boolean);
        } catch {
            return [];
        }
    }

    async function importPost() {
        const path = location.pathname;
        const post = postPath.exec(path);
        if (!post) return null;
        const [, kind, code] = post;
        const pageBlocks = Array.from(document.querySelectorAll('script[type="application/json"]'), node => node.textContent);
        let items = readPost(pageBlocks, code);
        if (!items.length) items = await fromApi(code);
        if (!items.length) {
            try {
                const response = await content.fetch(location.href, {
                    credentials: 'same-origin', redirect: 'error', signal: AbortSignal.timeout(7000),
                });
                if (response.ok) {
                    const blocks = (await response.text()).matchAll(/<script\b[^>]*\btype=["']application\/json["'][^>]*>([\s\S]*?)<\/script\s*>/gi);
                    items = readPost(Array.from(blocks, block => block[1]), code);
                }
            } catch {}
        }
        if (location.pathname !== path) return null;
        if (!items.length) items = renderedMedia(code);
        items = [...new Map(items.map(item => [item.url, item])).values()].slice(0, 20);
        const payload = { version: 1, kind, code, items };
        while (JSON.stringify(payload).length > 48000) items.pop();
        return items.length ? payload : null;
    }

    const port = browser.runtime.connectNative('instatheftInstagram');
    port.onMessage.addListener(async request => {
        if (request?.action !== 'import' || !Number.isSafeInteger(request.id)) return;
        const payload = await importPost().catch(() => null);
        port.postMessage({ id: request.id, payload });
    });
})();
