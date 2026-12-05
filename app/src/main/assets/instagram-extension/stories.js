(() => {
    // Stories e destaques que o próprio site do Instagram carregou para a conta.
    //
    // No navegador do app, a consulta direta de stories (feed/reels_media) responde 500, e o site
    // busca os stories por GraphQL depois de abrir a página, então eles não ficam no HTML. Aqui a
    // extensão lê uma cópia das respostas que o site recebe (repassadas sem alteração) e guarda, só
    // na memória e por pouco tempo, os itens de story de cada usuário/destaque. Nada vai para o
    // diagnóstico além de contagens.

    const MAX_BODY = 6 * 1024 * 1024;
    const MAX_KEYS = 40;
    const MAX_ITEMS = 100;
    const TTL = 60 * 60 * 1000;
    const store = new Map(); // chave ("user:nome" ou "highlight:ID") -> { at, items: Map(id -> item) }
    const stats = { responses: 0, withStories: 0, errors: 0 };

    function slim(node) {
        const item = { media_type: node.media_type, taken_at: Number(node.taken_at) || 0 };
        if (node.image_versions2?.candidates) item.image_versions2 = { candidates: node.image_versions2.candidates };
        if (Array.isArray(node.video_versions)) item.video_versions = node.video_versions;
        return item;
    }

    function remember(key, id, item) {
        let entry = store.get(key);
        if (!entry) {
            entry = { at: Date.now(), items: new Map() };
            store.set(key, entry);
        }
        entry.at = Date.now();
        if (entry.items.size < MAX_ITEMS || entry.items.has(id)) entry.items.set(id, item);
    }

    function prune() {
        const now = Date.now();
        for (const [key, entry] of store) if (now - entry.at > TTL) store.delete(key);
        while (store.size > MAX_KEYS) store.delete(store.keys().next().value);
    }

    function scan(root) {
        let found = 0;
        const queue = [{ node: root, owner: null, highlight: null, reel: false }];
        for (let index = 0; index < queue.length && index < 200000; index++) {
            const { node, owner: parentOwner, highlight: parentHighlight, reel: parentReel } = queue[index];
            if (!node || typeof node !== 'object') continue;
            let owner = parentOwner;
            let highlight = parentHighlight;
            let reel = parentReel;
            if (Array.isArray(node.items)) {
                const reelId = String(node.id ?? node.reel_id ?? '');
                const match = /^highlight:(\d{1,25})$/.exec(reelId);
                highlight = match ? match[1] : null;
                if (typeof node.user?.username === 'string') owner = node.user.username.toLowerCase();
                // Um "reel" de stories: lista de itens com prazo de expiração ou tipo de reel.
                reel = highlight != null || node.reel_type != null || node.expiring_at != null || node.latest_reel_media != null;
            }
            const media = node.image_versions2 || Array.isArray(node.video_versions);
            const isStory = node.product_type === 'story' || node.expiring_at != null || reel;
            if (media && isStory && !Array.isArray(node.items)) {
                const itemOwner = typeof node.user?.username === 'string' ? node.user.username.toLowerCase() : owner;
                const id = String(node.pk ?? node.id ?? node.image_versions2?.candidates?.[0]?.url ?? index);
                if (highlight) remember('highlight:' + highlight, id, slim(node));
                else if (itemOwner) remember('user:' + itemOwner, id, slim(node));
                found++;
                continue;
            }
            for (const child of Object.values(node)) {
                if (queue.length >= 200000) break;
                if (child && typeof child === 'object') queue.push({ node: child, owner, highlight, reel });
            }
        }
        return found;
    }

    function parse(text) {
        const body = text.replace(/^for \(;;\);/, '');
        try { return [JSON.parse(body)]; } catch {}
        // Respostas GraphQL em partes: um JSON por linha.
        return body.split(/\r?\n/).filter(line => line.startsWith('{')).map(line => {
            try { return JSON.parse(line); } catch { return null; }
        }).filter(Boolean);
    }

    function capture(details) {
        if (details.tabId < 0) return;
        let filter;
        try { filter = browser.webRequest.filterResponseData(details.requestId); } catch { return; }
        const decoder = new TextDecoder('utf-8');
        let text = '';
        let tooBig = false;
        filter.ondata = event => {
            filter.write(event.data); // a página recebe a resposta original, sem atraso
            if (tooBig) return;
            text += decoder.decode(event.data, { stream: true });
            if (text.length > MAX_BODY) { tooBig = true; text = ''; }
        };
        filter.onstop = () => {
            filter.close();
            if (tooBig) return;
            text += decoder.decode();
            stats.responses++;
            if (!text.includes('image_versions2') && !text.includes('video_versions')) return;
            try {
                let found = 0;
                for (const root of parse(text)) found += scan(root);
                if (found) stats.withStories++;
                prune();
            } catch {
                stats.errors++;
            }
        };
        filter.onerror = () => {
            stats.errors++;
            try { filter.disconnect(); } catch {}
        };
    }

    browser.webRequest.onBeforeRequest.addListener(capture, {
        urls: [
            'https://*.instagram.com/graphql/query*',
            'https://*.instagram.com/api/graphql*',
            'https://*.instagram.com/api/v1/feed/*',
        ],
        types: ['xmlhttprequest'],
    }, ['blocking']);

    browser.runtime.onMessage.addListener(message => {
        if (message?.action !== 'captured' || typeof message.key !== 'string') return undefined;
        if (!/^(user:[a-z0-9._]{1,30}|highlight:\d{1,25})$/.test(message.key)) return undefined;
        prune();
        const items = [...(store.get(message.key)?.items.values() || [])].sort((a, b) => a.taken_at - b.taken_at);
        return Promise.resolve({ items, ...stats });
    });
})();
