<p align="center">
  <img src="docs/banner.svg" alt="Instatheft" width="100%">
</p>

<p align="center">
  <a href="https://github.com/Ald3b4r4n/Instatheft/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/Ald3b4r4n/Instatheft?style=for-the-badge&color=EC4899"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-7C3AED?style=for-the-badge&logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Compose-F59E0B?style=for-the-badge&logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="MIT" src="https://img.shields.io/badge/licen%C3%A7a-MIT-0F0B1A?style=for-the-badge"></a>
</p>

<p align="center">
  <b>🇧🇷 <a href="#-português">Português</a></b> · <b>🇺🇸 <a href="#-english">English</a></b>
</p>

---

## 🇧🇷 Português

**Instatheft** é um app Android, livre e de código aberto, para baixar **fotos, vídeos, Reels, IGTV e carrosséis** do Instagram, de perfis públicos e também de **perfis privados que você segue** (com login opcional). Tudo acontece **no seu aparelho**: sem servidor intermediário, sem anúncios e sem coleta de dados.

### ⬇️ Download

Baixe o APK mais recente em **[Releases](https://github.com/Ald3b4r4n/Instatheft/releases/latest)** e instale (permita "instalar apps desconhecidos" se o Android pedir). Cada release traz o hash **SHA-256** para conferir o arquivo.

> Requer Android 8.0 (API 26) ou superior.

### ✨ Recursos

- 📸 Fotos, 🎬 vídeos, 🎞️ Reels, 📺 IGTV e 🗂️ carrosséis (todos os itens de uma vez ou um por um)
- 🔄 **Atualização pelo próprio app**: em Sobre, *Baixar e instalar* baixa a nova versão do GitHub, confere SHA-256 e assinatura e abre o instalador
- 🎵 **TikTok**: vídeos públicos, postagens de fotos e o áudio (MP3). Cole o link ou use *Compartilhar → Instatheft* no TikTok, inclusive links curtos `vm.tiktok.com`
- 𝕏 **X (antigo Twitter)**: vídeos, GIFs e fotos de posts públicos, na melhor qualidade disponível. Cole o link (`x.com` ou `twitter.com`) ou use *Compartilhar → Instatheft* no X
- 👤 **Foto de perfil** em alta resolução: cole o link do perfil ou o `@usuario` (funciona até com perfis privados)
- 🟢 **Status do WhatsApp e WhatsApp Business**: salve na galeria as fotos e vídeos de status que você já viu (aba Status)
- 🔐 **Perfis privados que você segue**: entre com sua conta do Instagram (opcional) no site oficial, dentro do app; a senha nunca passa pelo Instatheft
- 📤 Integração com o botão **Compartilhar** do Instagram: *Compartilhar → Instatheft*
- 📋 Botão **Colar** que já busca o link da área de transferência
- 📈 Progresso de cada download e notificação do sistema
- 🖼️ Arquivos salvos em `Imagens/Instatheft` e `Filmes/Instatheft`, visíveis na galeria
- 🕘 Histórico local para baixar de novo depois
- 🌗 Tema claro, escuro ou do sistema
- 📱 Layout responsivo: barra inferior no celular, trilho lateral e grade ampla em tablets e paisagem
- 🔔 Aviso de nova versão direto das releases do GitHub
- 🌎 Interface em português e inglês

### 🧠 Como funciona

Antes de escrever o app, analisamos com o **REA** (engenharia reversa) como os sites populares de download resolvem o problema. Por exemplo, o front-end do snapinsta é só uma interface: ele envia o link para o próprio backend, que repassa a um serviço pago de terceiros. O Instatheft **não depende de servidor de ninguém**: a extração roda no aparelho, em duas etapas.

1. **Página pública de incorporação** (`/p/{código}/embed/captioned/`): a mesma página que sites usam para incorporar posts. O app lê o JSON da mídia que vem nela.
2. **Consulta GraphQL pública da web**: usada pelo próprio Instagram para visitantes sem login. Só entra quando a incorporação não traz a URL do vídeo.

O parser aceita os dois formatos que o Instagram usa (`shortcode_media` e `items[]` da API v1) e procura o nó de mídia de forma recursiva, o que o torna resistente a mudanças de estrutura. Os downloads usam o `DownloadManager` do Android, então continuam em segundo plano.

#### TikTok

O app abre a página pública do vídeo (versão para celular) e lê o JSON que ela já traz (`api-data` → `videoDetail.itemInfo.itemStruct`): endereço do vídeo, fotos do carrossel, música, capa e autor. O servidor de vídeo do TikTok só entrega o arquivo com os cookies que essa mesma página criou, então eles vão junto com o download e ficam apenas na memória. Links curtos (`vm.tiktok.com`, `vt.tiktok.com`, `tiktok.com/t/`) são resolvidos antes. Vídeos privados ou só para amigos não são baixados. Se o TikTok mostrar a verificação anti-robô, o app avisa e não tenta contorná-la.

#### X (antigo Twitter)

O app consulta o endpoint público de incorporação do X (`cdn.syndication.twimg.com/tweet-result`), o mesmo usado pelos posts incorporados em sites, sem login. Dele vêm o autor, o texto, as fotos (baixadas no tamanho original) e as versões MP4 de vídeos e GIFs; o app escolhe a de maior bitrate. Se o post só citar outro com mídia, baixa a do post citado. Posts de contas protegidas, marcados como sensíveis ou apagados não aparecem nesse endpoint, e o app não tenta contornar.

#### Foto de perfil

A foto de perfil é pública no Instagram, mesmo em perfis privados. O app tenta, em ordem: a página pública do perfil (150 px), a consulta `web_profile_info` (normalmente 320 px) e, com sessão, `users/{id}/info` (até 1080 px). Fica a maior versão encontrada.

#### Status do WhatsApp

O WhatsApp guarda no aparelho os status que você já viu, na pasta `Android/media/com.whatsapp/WhatsApp/Media/.Statuses`. O Android não deixa um app ler a pasta de outro, então na primeira vez o Instatheft abre o seletor de pastas do sistema já nessa pasta: você toca em **Usar esta pasta → Permitir**. O app só lê essa pasta e copia para `Imagens/Instatheft/Status` ou `Filmes/Instatheft/Status` o que você escolher salvar.

#### Perfis privados (login opcional)

Não existe forma legítima de ver um perfil privado sem acesso a ele. O que o Instatheft faz é usar **a sua própria conta**, então só baixa o que você já consegue ver no Instagram:

1. Em **Sobre → Conta do Instagram** (ou no botão do erro "perfil privado"), o app abre `instagram.com/accounts/login` numa WebView. Você entra no **site oficial**, inclusive com 2FA. O app não lê o formulário e nunca vê a senha. O **gerenciador de senhas do celular** (Google, Samsung Pass, Bitwarden…) sugere a conta do Instagram salva, então o login costuma ser um toque.
2. Quando o cookie de sessão aparece, a tela fecha. Os cookies ficam no armazenamento privado da WebView do app, e **Sair da conta** apaga tudo.
3. A sessão só entra em ação quando a busca anônima falha: a mesma consulta GraphQL, agora autenticada, e depois `api/v1/media/{id}/info`.

**O login dentro do app não termina?** O Instagram às vezes barra logins feitos dentro de apps. Use a opção avançada **Importar sessão de um computador**: entre em instagram.com no computador, abra as ferramentas do desenvolvedor (F12) → *Application/Storage* → *Cookies*, copie o valor de `sessionid` e cole no app. O Instatheft confere a sessão no Instagram antes de salvar. Esse código vale como sua senha enquanto a sessão estiver aberta: não compartilhe. A tela de login também mostra uma linha de diagnóstico (página atual e quais cookies existem, nunca os valores).

> ⚠️ Use com moderação: muitas buscas seguidas podem fazer o Instagram limitar a conta. Stories ainda não são suportados.

### 🛠️ Compilar pelo terminal

Nada de Android Studio nem emulador: tudo é feito com Gradle.

**Requisitos:** JDK 17+, Android SDK com `platforms;android-37` e `build-tools` (variável `ANDROID_HOME`).

```powershell
# testes + APK de debug
./gradlew testDebugUnitTest assembleDebug

# APK de release assinado em dist/ (precisa de keystore.properties)
./scripts/build-release.ps1
```

<details>
<summary><b>Configurar a assinatura de release</b></summary>

Crie uma keystore (fora do Git) e um `keystore.properties` na raiz. Os dois já estão no `.gitignore`:

```powershell
keytool -genkeypair -keystore .signing/instatheft-release.jks -alias instatheft -keyalg RSA -keysize 4096 -validity 10000
```

```properties
storeFile=.signing/instatheft-release.jks
storePassword=********
keyAlias=instatheft
keyPassword=********
```

Em CI, use as variáveis `INSTATHEFT_STORE_FILE`, `INSTATHEFT_STORE_PASSWORD`, `INSTATHEFT_KEY_ALIAS` e `INSTATHEFT_KEY_PASSWORD`.
</details>

### 🏷️ Versões

O projeto segue **[SemVer](https://semver.org/lang/pt-BR/)**. A fonte única da versão é o [`version.properties`](version.properties) (`versionCode = MAJOR×10000 + MINOR×100 + PATCH`).

```powershell
./scripts/bump-version.ps1 minor   # 1.0.0 -> 1.1.0
# atualize CHANGELOG.md e as notas em ui/Changelog.kt
./scripts/build-release.ps1
./scripts/publish-release.ps1      # cria a tag vX.Y.Z e a GitHub Release com o APK
```

O histórico completo está no [CHANGELOG.md](CHANGELOG.md) e também aparece no app, em **Sobre → Novidades**.

### 🗂️ Estrutura

```
app/src/main/java/br/com/antoniorafael/instatheft/
├── data/
│   ├── InstagramUrl.kt        # reconhece links (post, reel, tv, stories)
│   ├── InstagramExtractor.kt  # incorporação → GraphQL → (com sessão) GraphQL/API v1
│   ├── InstagramSession.kt    # sessão opcional via WebView (cookies, nunca a senha)
│   ├── MediaParser.kt         # JSON/HTML → InstagramPost (puro, testado)
│   ├── TikTokUrl.kt           # links do TikTok (completos, embed e curtos)
│   ├── TikTokExtractor.kt     # página pública → post + cookies do download
│   ├── TikTokParser.kt        # JSON da página do TikTok → InstagramPost (puro, testado)
│   ├── XUrl.kt                # links de posts do X/Twitter
│   ├── XExtractor.kt          # endpoint público de incorporação do X
│   ├── XParser.kt             # JSON do X → InstagramPost (puro, testado)
│   ├── MediaDownloader.kt     # DownloadManager + progresso
│   ├── AppPreferences.kt      # histórico e tema (DataStore)
│   └── UpdateChecker.kt       # última release no GitHub + SemVer
└── ui/
    ├── InstatheftRoot.kt      # navegação responsiva (barra/trilho)
    ├── MainViewModel.kt
    ├── screens/               # Início, Histórico, Sobre
    └── theme/                 # cores, tipografia, componentes
```

**Stack:** Kotlin 2.4 · Jetpack Compose (Material 3) · OkHttp · Coil 3 · kotlinx.serialization · DataStore · AGP 9 / Gradle 9.

### 👨‍💻 Sobre o desenvolvedor

Criado por **Antônio Rafael**, desenvolvedor Full Stack e fundador da **AR Software Development**, uma software house que cria sistemas web, aplicativos, automações e MVPs.

- 🌐 Portfólio: **[antoniorafael.com.br](https://www.antoniorafael.com.br/)**
- 🏢 Empresa: **[arsoftwaredevelopment.com.br](https://www.arsoftwaredevelopment.com.br/)**

### ⚖️ Uso responsável

O Instatheft é um projeto independente, **sem afiliação ao Instagram, à Meta, ao TikTok ou ao X**. Baixe apenas para **uso pessoal** e respeite os direitos autorais e a privacidade de quem publicou. Conteúdo de perfis privados foi compartilhado só com os seguidores: **não repasse nem republique sem autorização**. O uso é de responsabilidade de cada usuário.

---

## 🇺🇸 English

**Instatheft** is a free and open-source Android app for downloading **photos, videos, Reels, IGTV and carousels** from Instagram, from public profiles and also from **private profiles you follow** (optional login). Everything runs **on your device**: no middleman server, no ads and no data collection.

### ⬇️ Download

Grab the latest APK from **[Releases](https://github.com/Ald3b4r4n/Instatheft/releases/latest)** and install it (allow "install unknown apps" if Android asks). Every release includes a **SHA-256** hash so you can verify the file.

> Requires Android 8.0 (API 26) or newer.

### ✨ Features

- 📸 Photos, 🎬 videos, 🎞️ Reels, 📺 IGTV and 🗂️ carousels (all items at once or one by one)
- 🔄 **In-app updates**: in About, *Download and install* fetches the new version from GitHub, checks SHA-256 and signature and opens the installer
- 🎵 **TikTok**: public videos, photo posts and the audio (MP3). Paste the link or use *Share → Instatheft* in TikTok, short `vm.tiktok.com` links included
- 𝕏 **X (formerly Twitter)**: videos, GIFs and photos from public posts, in the best available quality. Paste the link (`x.com` or `twitter.com`) or use *Share → Instatheft* in X
- 👤 **Profile pictures** in high resolution: paste the profile link or the `@username` (works even with private profiles)
- 🟢 **WhatsApp and WhatsApp Business statuses**: save photos and videos from statuses you have already viewed to your gallery (Status tab)
- 🔐 **Private profiles you follow**: sign in with your Instagram account (optional) on the official site, inside the app; your password never goes through Instatheft
- 📤 Works with Instagram's **Share** button: *Share → Instatheft*
- 📋 **Paste** button that searches the copied link right away
- 📈 Per-item download progress and system notification
- 🖼️ Files saved to `Pictures/Instatheft` and `Movies/Instatheft`, visible in your gallery
- 🕘 Local history so you can download again later
- 🌗 Light, dark or system theme
- 📱 Responsive layout: bottom bar on phones, navigation rail and wide grid on tablets and landscape
- 🔔 New-version notice straight from GitHub releases
- 🌎 Portuguese and English UI

### 🧠 How it works

Before writing the app, we used **REA** (reverse engineering) to study how popular download sites solve the problem. For example, snapinsta's front end is only a UI: it sends the link to its own backend, which forwards it to a paid third-party service. Instatheft **depends on nobody's server**: extraction runs on the device in two steps.

1. **Public embed page** (`/p/{code}/embed/captioned/`): the same page websites use to embed posts. The app reads the media JSON it contains.
2. **Public web GraphQL query**: used by Instagram itself for logged-out visitors. It only runs when the embed page does not include the video URL.

The parser accepts both formats Instagram uses (`shortcode_media` and API v1 `items[]`) and searches for the media node recursively, so it survives structural changes. Downloads use Android's `DownloadManager`, so they keep going in the background.

#### TikTok

The app opens the video's public page (mobile version) and reads the JSON it already includes (`api-data` → `videoDetail.itemInfo.itemStruct`): video URL, carousel photos, music, cover and author. TikTok's video server only serves the file with the cookies that same page created, so they go along with the download and stay in memory only. Short links (`vm.tiktok.com`, `vt.tiktok.com`, `tiktok.com/t/`) are resolved first. Private and friends-only videos are not downloaded. If TikTok shows its anti-bot check, the app says so and does not try to get around it.

#### X (formerly Twitter)

The app queries X's public embed endpoint (`cdn.syndication.twimg.com/tweet-result`), the same one used by posts embedded on websites, with no login. It provides the author, the text, the photos (downloaded at original size) and the MP4 versions of videos and GIFs; the app picks the highest bitrate. If the post only quotes another one with media, it downloads the quoted post's media. Posts from protected accounts, marked as sensitive or deleted are not available there, and the app does not try to get around that.

#### Profile pictures

Profile pictures are public on Instagram, even for private profiles. The app tries, in order: the public profile page (150 px), the `web_profile_info` query (usually 320 px) and, with a session, `users/{id}/info` (up to 1080 px). The largest version found is used.

#### WhatsApp statuses

WhatsApp keeps the statuses you have viewed on the device, in `Android/media/com.whatsapp/WhatsApp/Media/.Statuses`. Android does not let one app read another app's folder, so the first time Instatheft opens the system folder picker already in that folder: tap **Use this folder → Allow**. The app only reads that folder and copies whatever you choose to save to `Pictures/Instatheft/Status` or `Movies/Instatheft/Status`.

#### Private profiles (optional login)

There is no legitimate way to see a private profile without access to it. Instatheft uses **your own account**, so it only downloads what you can already see on Instagram:

1. Under **About → Instagram account** (or from the "private profile" error), the app opens `instagram.com/accounts/login` in a WebView. You sign in on the **official site**, 2FA included. The app does not read the form and never sees your password. Your **phone's password manager** (Google, Samsung Pass, Bitwarden…) suggests the saved Instagram account, so signing in is usually one tap.
2. As soon as the session cookie appears, the screen closes. Cookies stay in the app's private WebView storage, and **Sign out** wipes them.
3. The session is only used when the anonymous lookup fails: the same GraphQL query, now authenticated, then `api/v1/media/{id}/info`.

**Sign-in inside the app never finishes?** Instagram sometimes blocks logins made inside apps. Use the advanced option **Import a session from a computer**: sign in at instagram.com on a computer, open the developer tools (F12) → *Application/Storage* → *Cookies*, copy the value of `sessionid` and paste it into the app. Instatheft checks the session with Instagram before saving it. That code works like your password while the session is open: never share it. The sign-in screen also shows a diagnostic line (current page and which cookies exist, never their values).

> ⚠️ Use in moderation: many searches in a row can make Instagram limit the account. Stories are not supported yet.

### 🛠️ Build from the terminal

No Android Studio and no emulator: everything runs through Gradle.

**Requirements:** JDK 17+, Android SDK with `platforms;android-37` and `build-tools` (`ANDROID_HOME` set).

```powershell
# tests + debug APK
./gradlew testDebugUnitTest assembleDebug

# signed release APK in dist/ (needs keystore.properties)
./scripts/build-release.ps1
```

See the Portuguese section above for the signing setup. CI can use the `INSTATHEFT_*` environment variables instead of `keystore.properties`.

### 🏷️ Versioning

The project follows **[SemVer](https://semver.org/)**. [`version.properties`](version.properties) is the single source of truth (`versionCode = MAJOR×10000 + MINOR×100 + PATCH`).

```powershell
./scripts/bump-version.ps1 minor   # 1.0.0 -> 1.1.0
./scripts/build-release.ps1
./scripts/publish-release.ps1      # creates tag vX.Y.Z and the GitHub Release with the APK
```

See [CHANGELOG.md](CHANGELOG.md), also shown in the app under **About → What's new**.

### 👨‍💻 About the developer

Built by **Antônio Rafael**, Full Stack developer and founder of **AR Software Development**, a software house that builds web systems, mobile apps, automations and MVPs.

- 🌐 Portfolio: **[antoniorafael.com.br](https://www.antoniorafael.com.br/)**
- 🏢 Company: **[arsoftwaredevelopment.com.br](https://www.arsoftwaredevelopment.com.br/)**

### ⚖️ Responsible use

Instatheft is an independent project, **not affiliated with Instagram, Meta, TikTok or X**. Only download for **personal use** and respect the copyright and privacy of whoever posted it. Content from private profiles was shared only with followers: **do not pass it on or repost it without permission**. Each user is responsible for how they use the app.

---

<p align="center">Feito com ♥ no Brasil · Made with ♥ in Brazil<br>MIT © 2026 Antônio Rafael</p>
