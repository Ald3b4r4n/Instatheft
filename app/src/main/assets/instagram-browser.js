void (() => {
    const portuguese = navigator.language.startsWith('pt');
    const message = (pt, en) => portuguese ? pt : en;
    const match = /^\/(?:[\w.]+\/)?(p|reel|reels|tv)\/([\w-]{5,64})\/?$/.exec(location.pathname);
    if (!/^https:\/\/((www|m)\.)?instagram\.com$/.test(location.origin) || !match) {
        alert(message('Abra a publicação no Instagram Web.', 'Open the post on Instagram Web.'));
        return;
    }
    const [, kind, code] = match;
    const matchesCode = value => value === code || (code.length > 11 && value === code.slice(0, 11));

    function mediaUrl(value, type) {
        if (typeof value !== 'string' || value.length > 4096) return null;
        try {
            const url = new URL(value);
            const allowedHost = /(^|\.)(cdninstagram\.com|fbcdn\.net)$/.test(url.hostname);
            const extension = type === 'video' ? /\.mp4$/i : /\.(jpe?g|png|webp|avif|heic)$/i;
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

    function readPost(blocks) {
        let best = [];
        for (const content of blocks) {
            if (!content.includes('"' + code + '"') && !content.includes('"' + code.slice(0, 11) + '"')) continue;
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
                queue.push(...Object.values(node).filter(child => child && typeof child === 'object').slice(0, 50000));
            }
        }
        return best;
    }

    document.getElementById('instatheft-instagram-media')?.remove();
    const panel = document.createElement('dialog');
    panel.id = 'instatheft-instagram-media';
    panel.ariaLabel = 'Instatheft';
    const status = document.createElement('p');
    status.textContent = 'Instatheft…';
    const unavailable = message('Nenhum arquivo disponível.', 'No downloadable files.');
    const close = document.createElement('button');
    close.textContent = message('Fechar', 'Close');
    close.onclick = () => panel.remove();
    panel.append(status, close);
    document.body.append(panel);
    panel.showModal();

    void (async () => {
        const originalPath = location.pathname;
        let items = readPost([...document.querySelectorAll('script[type="application/json"]')].map(script => script.textContent));
        if (!items.length) {
            try {
                const response = await fetch(location.href, { redirect: 'error', signal: AbortSignal.timeout(8000) });
                if (response.ok) {
                    const blocks = (await response.text()).matchAll(/<script\b[^>]*\btype=["']application\/json["'][^>]*>([\s\S]*?)<\/script\s*>/gi);
                    items = readPost(Array.from(blocks, block => block[1]));
                }
            } catch {}
        }
        if (!panel.open || location.pathname !== originalPath) { panel.remove(); return; }
        items = [...new Map(items.map(item => [item.url, item])).values()].slice(0, 20);
        if (!items.length) {
            status.textContent = unavailable;
            return;
        }
        const payload = { version: 1, kind, code, items };
        while (JSON.stringify(payload).length > 48000) items.pop();
        const open = document.createElement('a');
        open.href = 'intent://instagram-media#Intent;scheme=instatheft;package=__INSTATHEFT_PACKAGE__;S.instagramBrowserMedia=' + encodeURIComponent(JSON.stringify(payload)) + ';end';
        open.style.marginRight = '12px';
        open.textContent = message('Abrir no Instatheft', 'Open in Instatheft');
        open.onclick = event => {
            if (location.pathname !== originalPath) { event.preventDefault(); panel.remove(); }
        };
        status.textContent = 'Instatheft';
        panel.insertBefore(open, close);
        open.focus();
    })().catch(() => {
        status.textContent = unavailable;
    });
})();
