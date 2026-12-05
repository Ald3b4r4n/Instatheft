void (() => {
    const postPath = /^\/(?:[\w.]+\/)?(p|reel|reels|tv)\/([\w-]{5,64})\/?$/;
    const origin = /^https:\/\/((www|m)\.)?instagram\.com$/;
    if (!origin.test(location.origin)) return;

    // Resumo para o diagnóstico: só contagens e motivos fixos, nunca endereços ou ids.
    let trace = [];
    function note(event) {
        const text = String(event).toLowerCase();
        if (trace.length < 40 && trace[trace.length - 1] !== text) trace.push(text);
    }

    function rejected(type, reason) {
        note(type + ' rejected ' + reason);
        return null;
    }

    function mediaUrl(value, type) {
        if (typeof value !== 'string') return null;
        if (value.length > 8192) return rejected(type, 'length');
        // Validação só com texto: no script de conteúdo do Firefox, objetos URL/URLSearchParams
        // passam por wrappers e lançavam erro, o que recusava toda mídia ("rejected invalid").
        const match = /^https:\/\/([a-z0-9.-]+)(\/[^?#\s]*)(\?[^#\s]*)?(#.*)?$/i.exec(value);
        if (!match) return rejected(type, /^https:/i.test(value) ? 'invalid' : 'scheme');
        const [, host, path, search = ''] = match;
        if (!/(^|\.)(cdninstagram\.com|fbcdn\.net)$/i.test(host)) return rejected(type, 'host');
        // Vídeos: MP4 ou endereço assinado sem extensão; nunca segmentos de streaming (.m4s, .mpd).
        const extension = type === 'video' ? /(\.mp4|\/[^./]+)$/i : /\.(jpe?g|png|webp|avif|heic)$/i;
        if (!extension.test(path)) return rejected(type, 'extension');
        if (/[?&](bytestart|byteend|range)=/i.test(search)) return rejected(type, 'range');
        return 'https://' + host.toLowerCase() + path + search;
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

    const highlightPath = /^\/stories\/highlights\/(\d{1,25})\/?$/;
    const storyPath = /^\/stories\/([A-Za-z0-9._]{1,30})(?:\/\d{1,25})?\/?$/;
    const profilePath = /^\/([A-Za-z0-9._]{1,30})\/?$/;
    const reserved = new Set(['p', 'reel', 'reels', 'tv', 'stories', 's', 'explore', 'accounts', 'direct', 'about',
        'developer', 'legal', 'web', 'api', 'graphql', 'emails', 'challenge', 'privacy', 'terms', 'ajax', 'static',
        'oauth', 'session', 'nametag', 'directory', 'topics', 'locations', 'popular', 'lite', 'meta', 'auth_platform',
        'help', 'press', 'jobs', 'blog', 'download', 'contact', 'your_activity', 'highlights']);

    // O que está aberto: post, stories de um usuário, destaque ou perfil. Nos stories o endereço muda
    // a cada story que passa, então o alvo é o usuário (todos os stories dele).
    function targetAt(pathname) {
        let match = postPath.exec(pathname);
        if (match) return { kind: match[1], code: match[2] };
        match = highlightPath.exec(pathname);
        if (match) return { kind: 'highlight', code: match[1] };
        match = storyPath.exec(pathname);
        if (match && match[1].toLowerCase() !== 'highlights') return { kind: 'story', code: match[1].toLowerCase() };
        match = profilePath.exec(pathname);
        if (match && !reserved.has(match[1].toLowerCase())) return { kind: 'profile', code: match[1].toLowerCase() };
        return null;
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

    // Logado, o site do Instagram busca posts, stories e perfis na própria API web, com a sessão da
    // conta. A extensão faz as mesmas consultas, só para a página aberta.
    async function apiJson(path, label) {
        const headers = { 'X-IG-App-ID': '936619743392459', 'X-Requested-With': 'XMLHttpRequest' };
        const csrf = cookie('csrftoken');
        if (csrf) headers['X-CSRFToken'] = csrf;
        try {
            const claim = sessionStorage.getItem('www-claim-v2');
            if (claim) headers['X-IG-WWW-Claim'] = claim;
        } catch {}
        try {
            const response = await content.fetch(path, {
                credentials: 'same-origin', redirect: 'error', headers, signal: AbortSignal.timeout(8000),
            });
            note(label + ' status ' + response.status);
            if (!response.ok) return null;
            // JSON.parse aqui (e não response.json()) cria os objetos no contexto da extensão,
            // sem os wrappers que o Firefox põe em objetos vindos da página.
            const text = await response.text();
            try { return JSON.parse(text); } catch { note(label + ' not json'); return null; }
        } catch (error) {
            note(label + ' error ' + (error?.name || 'unknown'));
            return null;
        }
    }

    function describe(label, media) {
        note(label + ' media type ' + media.media_type + ' videos ' + (Array.isArray(media.video_versions) ? media.video_versions.length : 'none') +
            ' images ' + (Array.isArray(media.image_versions2?.candidates) ? media.image_versions2.candidates.length : 'none') +
            (media.video_dash_manifest ? ' dash' : ''));
    }

    async function fromApi(code) {
        const id = mediaId(code);
        if (!id) return [];
        const data = await apiJson('/api/v1/media/' + id + '/info/', 'api');
        const item = data?.items?.[0];
        note('api items ' + (Array.isArray(data?.items) ? data.items.length : 'none'));
        if (!item) return [];
        const source = Array.isArray(item.carousel_media) && item.carousel_media.length ? item.carousel_media : [item];
        source.slice(0, 3).forEach(media => describe('api', media));
        return source.slice(0, 60).map(mediaItem).filter(Boolean);
    }

    const numeric = value => {
        const text = typeof value === 'number' ? String(value) : value;
        return typeof text === 'string' && /^\d{1,25}$/.test(text) ? text : null;
    };

    // Procura nos blocos JSON o objeto do usuário (username igual, com id/pk numérico).
    function findUser(blocks, username) {
        for (const content of blocks) {
            if (!content.includes('"' + username + '"')) continue;
            let root;
            try { root = JSON.parse(content); } catch { continue; }
            const queue = [root];
            for (let index = 0; index < queue.length && index < 50000; index++) {
                const node = queue[index];
                if (!node || typeof node !== 'object') continue;
                if (typeof node.username === 'string' && node.username.toLowerCase() === username) {
                    const id = numeric(node.pk) || numeric(node.pk_id) || numeric(node.id);
                    if (id) return Object.assign({}, node, { id });
                }
                for (const child of Object.values(node)) {
                    if (queue.length >= 50000) break;
                    if (child && typeof child === 'object') queue.push(child);
                }
            }
        }
        return null;
    }

    function jsonBlocks(html) {
        return Array.from(html.matchAll(/<script\b[^>]*\btype=["']application\/json["'][^>]*>([\s\S]*?)<\/script\s*>/gi), block => block[1]);
    }

    // O id da conta: da página aberta, do HTML do perfil, da busca do site ou da consulta de perfil.
    // (A 1.11.0 só usava web_profile_info, que respondeu 404 no navegador do app.)
    async function profileUser(username) {
        const pageBlocks = Array.from(document.querySelectorAll('script[type="application/json"]'), node => node.textContent);
        let user = findUser(pageBlocks, username);
        if (user) { note('profile id page'); return user; }
        try {
            const response = await content.fetch('/' + encodeURIComponent(username) + '/', {
                credentials: 'same-origin', redirect: 'error', signal: AbortSignal.timeout(7000),
            });
            note('profile html status ' + response.status);
            if (response.ok) {
                const html = await response.text();
                user = findUser(jsonBlocks(html), username);
                if (user) { note('profile id html'); return user; }
                const match = /"profile_id"\s*:\s*"(\d{1,25})"/.exec(html);
                if (match) { note('profile id html'); return { id: match[1], username }; }
            }
        } catch (error) {
            note('profile html error ' + (error?.name || 'unknown'));
        }
        const search = await apiJson('/web/search/topsearch/?context=blended&query=' + encodeURIComponent(username), 'profile search');
        const found = Array.isArray(search?.users) ? search.users.map(entry => entry?.user)
            .find(candidate => typeof candidate?.username === 'string' && candidate.username.toLowerCase() === username) : null;
        const foundId = found && (numeric(found.pk) || numeric(found.pk_id) || numeric(found.id));
        if (foundId) { note('profile id search'); return Object.assign({}, found, { id: foundId }); }
        const data = await apiJson('/api/v1/users/web_profile_info/?username=' + encodeURIComponent(username), 'profile');
        const apiUser = data?.data?.user;
        if (apiUser && numeric(apiUser.id)) { note('profile id api'); return apiUser; }
        note('profile id none');
        return null;
    }

    async function fromReel(reelId, label) {
        const data = await apiJson('/api/v1/feed/reels_media/?reel_ids=' + encodeURIComponent(reelId), label);
        const reel = data?.reels?.[reelId] || (Array.isArray(data?.reels_media) ? data.reels_media[0] : null);
        const items = Array.isArray(reel?.items) ? reel.items : [];
        note(label + ' items ' + items.length);
        if (items[0]) describe(label, items[0]);
        return items.slice(0, 60).map(mediaItem).filter(Boolean);
    }

    // Itens de story nos dados da página (o site já os carrega para tocar os stories).
    function storyItemsIn(blocks, username) {
        const found = new Map();
        for (const content of blocks) {
            if (!content.includes('image_versions2') && !content.includes('video_versions')) continue;
            let root;
            try { root = JSON.parse(content); } catch { continue; }
            const queue = [root];
            for (let index = 0; index < queue.length && index < 50000; index++) {
                const node = queue[index];
                if (!node || typeof node !== 'object') continue;
                const isStory = node.product_type === 'story' || node.expiring_at != null;
                const owner = String(node.user?.username || node.owner?.username || '').toLowerCase();
                if (isStory && (node.image_versions2 || node.video_versions) && (!username || owner === username)) {
                    const item = mediaItem(node);
                    if (item && found.size < 60) found.set(item.url, item);
                    continue;
                }
                for (const child of Object.values(node)) {
                    if (queue.length >= 50000) break;
                    if (child && typeof child === 'object') queue.push(child);
                }
            }
        }
        return [...found.values()];
    }

    // O story que está na tela: o endereço traz o id dele (/stories/usuario/ID/).
    async function currentStory() {
        const match = /^\/stories\/[A-Za-z0-9._]{1,30}\/(\d{1,25})\/?$/.exec(location.pathname);
        if (!match) {
            note('story current none parts ' + Math.min(location.pathname.split('/').filter(Boolean).length, 99));
            return [];
        }
        const data = await apiJson('/api/v1/media/' + match[1] + '/info/', 'story media');
        const item = data?.items?.[0];
        note('story media items ' + (Array.isArray(data?.items) ? data.items.length : 'none'));
        if (item) describe('story', item);
        const media = mediaItem(item);
        return media ? [media] : [];
    }

    // Último recurso: a mídia que está tocando no visualizador de stories.
    function renderedStory() {
        const visible = element => element.clientWidth >= 180 && element.clientHeight >= 180;
        const video = [...document.querySelectorAll('video')].find(visible);
        if (video) {
            const url = mediaUrl(String(video.currentSrc || video.src || ''), 'video');
            note('story rendered video ' + (url ? 'yes' : 'no'));
            return url ? [{ type: 'video', url, thumbnail: mediaUrl(String(video.poster || ''), 'image') }] : [];
        }
        const image = [...document.querySelectorAll('img')].filter(visible)
            .sort((a, b) => b.clientWidth * b.clientHeight - a.clientWidth * a.clientHeight)[0];
        const url = image ? mediaUrl(String(image.currentSrc || image.src || ''), 'image') : null;
        note('story rendered image ' + (url ? 'yes' : 'no'));
        return url ? [{ type: 'image', url }] : [];
    }

    // Stories que o site já recebeu para a conta (o script de fundo stories.js guarda uma cópia
    // das respostas). É a fonte principal: no app, a consulta direta de stories responde 500.
    async function captured(key, label) {
        try {
            const reply = await browser.runtime.sendMessage({ action: 'captured', key });
            const list = Array.isArray(reply?.items) ? reply.items : [];
            note(label + ' captured items ' + list.length + ' of ' + Math.min(reply?.responses || 0, 9999) +
                ' with ' + Math.min(reply?.withStories || 0, 9999));
            if (list[0]) describe(label, list[0]);
            return list.slice(0, 60).map(mediaItem).filter(Boolean);
        } catch (error) {
            note(label + ' captured error ' + (error?.name || 'unknown'));
            return [];
        }
    }

    // Stories: os que o site já carregou, os dados da página, a API e, por fim, o story aberto.
    async function fromStories(username) {
        let items = await captured('user:' + username, 'story');
        if (items.length) return items;
        const pageBlocks = Array.from(document.querySelectorAll('script[type="application/json"]'), node => node.textContent);
        items = storyItemsIn(pageBlocks, username);
        note('story page items ' + items.length);
        if (items.length) return items;
        const user = await profileUser(username);
        const id = numeric(user?.id);
        if (id) items = await fromReel(id, 'story');
        if (!items.length) items = await currentStory();
        if (!items.length) items = renderedStory();
        return items;
    }

    async function fromHighlight(code) {
        const pageBlocks = Array.from(document.querySelectorAll('script[type="application/json"]'), node => node.textContent)
            .filter(content => content.includes('highlight:' + code));
        let items = await captured('highlight:' + code, 'highlight');
        if (!items.length) items = await fromReel('highlight:' + code, 'highlight');
        if (!items.length) {
            items = storyItemsIn(pageBlocks, null);
            note('highlight page items ' + items.length);
        }
        if (!items.length) items = renderedStory();
        return items;
    }

    // Foto de perfil na tela (menor, mas é a mesma que a conta está vendo).
    function renderedAvatar(username) {
        const images = [...document.querySelectorAll('header img, img[alt]')];
        const image = images.find(candidate => {
            const alt = String(candidate.alt || '').toLowerCase();
            return alt.includes(username) && candidate.clientWidth >= 56;
        });
        return image ? mediaUrl(String(image.currentSrc || image.src || ''), 'image') : null;
    }

    async function fromProfile(username) {
        const user = await profileUser(username);
        let hd = null;
        const id = numeric(user?.id);
        if (id) {
            const info = await apiJson('/api/v1/users/' + id + '/info/', 'profile info');
            hd = info?.user?.hd_profile_pic_url_info?.url || null;
        }
        let url = mediaUrl(hd, 'image') || mediaUrl(user?.hd_profile_pic_url_info?.url, 'image') ||
            mediaUrl(user?.profile_pic_url_hd, 'image') || mediaUrl(user?.profile_pic_url, 'image');
        if (!url) {
            url = renderedAvatar(username);
            note('profile rendered ' + (url ? 'yes' : 'no'));
        }
        return url ? [{ type: 'image', url }] : [];
    }

    async function fromPost(code) {
        const pageBlocks = Array.from(document.querySelectorAll('script[type="application/json"]'), node => node.textContent);
        let items = readPost(pageBlocks, code);
        note('page items ' + items.length);
        if (!items.length) items = await fromApi(code);
        if (!items.length) {
            try {
                const response = await content.fetch(location.href, {
                    credentials: 'same-origin', redirect: 'error', signal: AbortSignal.timeout(7000),
                });
                note('html status ' + response.status);
                if (response.ok) {
                    const blocks = (await response.text()).matchAll(/<script\b[^>]*\btype=["']application\/json["'][^>]*>([\s\S]*?)<\/script\s*>/gi);
                    items = readPost(Array.from(blocks, block => block[1]), code);
                    note('html items ' + items.length);
                }
            } catch (error) {
                note('html error ' + (error?.name || 'unknown'));
            }
        }
        if (!items.length) {
            items = renderedMedia(code);
            note('rendered items ' + items.length);
        }
        return items;
    }

    async function importPost() {
        const target = targetAt(location.pathname);
        if (!target) return null;
        let items;
        if (target.kind === 'story') items = await fromStories(target.code);
        else if (target.kind === 'highlight') items = await fromHighlight(target.code);
        else if (target.kind === 'profile') items = await fromProfile(target.code);
        else items = await fromPost(target.code);
        const now = targetAt(location.pathname);
        if (!now || now.kind !== target.kind || now.code !== target.code) {
            note('page changed');
            return null;
        }
        items = [...new Map(items.map(item => [item.url, item])).values()].slice(0, 60);
        const payload = { version: 1, kind: target.kind, code: target.code, items };
        while (JSON.stringify(payload).length > 190000) items.pop();
        return items.length ? payload : null;
    }

    const port = browser.runtime.connectNative('instatheftInstagram');
    port.onMessage.addListener(async request => {
        if (request?.action !== 'import' || !Number.isSafeInteger(request.id)) return;
        trace = [];
        const payload = await importPost().catch(error => {
            note('import error ' + (error?.name || 'unknown'));
            return null;
        });
        port.postMessage({ id: request.id, payload, trace: trace.slice() });
    });
})();
