# Changelog

Todas as mudanças relevantes do Instatheft ficam registradas aqui.
O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e o projeto usa [SemVer](https://semver.org/lang/pt-BR/).

## [1.13.1] - 2026-12-14

### Adicionado
- **Encaminhados** em WhatsApp → Áudios: lista a pasta `WhatsApp Audio` e suas subpastas, com os áudios que chegam como arquivo. A 1.13.0 lia só `WhatsApp Voice Notes`, e os encaminhados não apareciam. A permissão é separada e pedida uma vez.

## [1.13.0] - 2026-12-14

### Adicionado
- **Lista de áudios do WhatsApp e do WhatsApp Business** (aba WhatsApp → Áudios): mensagens de voz já baixadas no aparelho, com data, duração, ouvir e salvar em `Música/Instatheft/WhatsApp`. Algumas versões do WhatsApp não oferecem **Compartilhar** em mensagens de voz, então o caminho da 1.12.0 não bastava.
- O acesso é concedido uma vez, só à pasta `WhatsApp Voice Notes`, pelo seletor do Android. O app apenas lê as subpastas semanais, oito semanas por vez.

### Alterado
- A aba **Status** agora se chama **WhatsApp**.

## [1.12.1] - 2026-12-14

### Alterado
- **Sobre** no mesmo modelo do Nephalem, do Vortex e do Zipt: cabeçalho com foto, cartão de atualização, apresentação, tecnologias e links (site, repositório, GitHub e LinkedIn). Aparência, Novidades e o aviso de uso responsável continuam na tela.
- O painel de nova versão acompanha o tema claro ou escuro.

## [1.12.0] - 2026-12-14

### Adicionado
- **Áudios e mensagens de voz do WhatsApp**, salvos em `Música/Instatheft/WhatsApp`, por dois caminhos:
  - **Compartilhar**: no WhatsApp, segure o áudio, toque em **Compartilhar** e escolha o Instatheft. Aceita um ou vários áudios e não precisa do WhatsApp Web.
  - **WhatsApp Web do app**: o **Baixar** do menu da mensagem agora salva áudios. O site revoga o link `blob:` 100 ms depois do clique, então a leitura começa no próprio clique. O áudio chega ao app em partes, com limite de 64 MB.
- O formato é reconhecido pelo conteúdo do arquivo (OGG/Opus, MP3, M4A, AAC, AMR, WAV, FLAC). Mensagens de voz `.opus` são salvas como `.ogg`, sem conversão.
- Áudios de visualização única continuam de fora: o WhatsApp não oferece **Baixar** neles.

## [1.11.7] - 2026-12-09

### Corrigido
- **Causa da tela branca do WhatsApp Web.** O diagnóstico da 1.11.6 mostrou que o conteúdo estava lá (`texts 12, media 10`, zoom 0.48), mas a raiz da página tinha altura zero (`center html 813x0`).
  - O `AndroidView` do Compose cria a view com `LayoutParams` `WRAP_CONTENT`. Nesse caso o WebView força a altura do layout da página a 0 (*force zero layout height*): `100vh`, `height: 100%` e tudo que depende da altura da tela viram zero, e o conteúdo fica cortado.
  - Até o WhatsApp mudar a página, a correção antiga escondia o problema, porque fixava em px a altura de `html`, `body`, `#app` e `.app-wrapper-web`.
  - Agora o `WhatsAppBrowserView` usa `MATCH_PARENT` nas duas dimensões. As correções da 1.11.4 a 1.11.6 continuam como reserva e só agem se a altura ainda vier errada.
- O diagnóstico mostra também a altura da raiz da página (`root …`).

## [1.11.6] - 2026-12-09

### Corrigido
- **WhatsApp Web** continuava branco na 1.11.5, mesmo com a altura certa (`height screen, vh fixed`). Ao forçar a largura de 800 px, o app agora também define a escala inicial (`initial-scale` = largura da tela ÷ 800). Sem isso, o WebView pode manter o zoom em 1 e mostrar só um pedaço ampliado da página.

### Diagnóstico
- A linha `page layout` ganhou: tamanho da janela, zoom (`visualViewport.scale`), deslocamento da área visível, quantos textos e imagens estão visíveis, e o elemento no centro da tela (tag e tamanho). São só números e rótulos, sem conteúdo da página.
- O layout é registrado de novo 4 s e 14 s depois de a página ficar pronta (`page layout later …`).

## [1.11.5] - 2026-12-09

### Corrigido
- **WhatsApp Web** continuava branco na 1.11.4. O diagnóstico novo mostrou `wrapper new, height zero`. O layout novo usa `height: 100vh` dentro de `#app` (por exemplo `.x1dr59a3` e a variável `--x15uhk7k: 100vh`). No WebView, `vh` vale 0, então ajustar só os contêineres de cima não resolvia.
- Agora o app mede 100vh com um elemento de teste invisível. Se o resultado for quase zero, ele troca `vh`, `dvh`, `svh` e `lvh` pela altura real em px nas regras de CSS da página, guardando os valores originais. Ele recalcula quando a tela muda de tamanho ou quando o WhatsApp acrescenta regras (verificação a cada 1 s). Se `vh` funciona, nada é alterado.
- O diagnóstico mostra `vh fixed` ou `vh native` na linha `page layout`.

## [1.11.4] - 2026-12-09

### Corrigido
- **WhatsApp Web** interno abria com a **tela branca**. O app encontrava a página pronta, mas o conteúdo não aparecia. O WhatsApp Web trocou a estrutura: o contêiner `.app-wrapper-web` não existe mais, e o layout usa classes geradas dentro de `#app`. Com isso, o app deixou de aplicar a largura de 800 px e o ajuste de altura que evitam a página em branco no WebView.
- O app agora usa o primeiro `<div>` de `#app` quando a classe antiga não existe. O ajuste também corrige o layout esticado muito além da tela, não só o recolhido. Ele passa a observar a página o tempo todo, porque o layout pode quebrar depois, ao trocar o QR pelas conversas.
- O diagnóstico do WhatsApp Web ganhou a linha `page layout …`, que mostra se a estrutura é a antiga ou a nova, a altura em faixas, a rolagem e se o ajuste foi aplicado.

## [1.11.3] - 2026-12-05

### Corrigido
- **Baixar stories** ainda falhava na 1.11.2. O diagnóstico mostrou três coisas:
  - não havia stories no HTML (`story page items 0`);
  - o endereço não trazia o id do story (`story current none`);
  - o vídeo na tela é um `blob:` (`video rejected scheme`).

  O site busca os stories por GraphQL depois de abrir a página. Agora um script de fundo da extensão (`stories.js`) lê uma cópia das respostas de `graphql/query`, `api/graphql` e `api/v1/feed/*`, que chegam à página sem alteração. Ele guarda na memória, por até 1 hora, os itens de story de cada usuário e destaque. **Baixar stories** e **Baixar destaque** usam primeiro esses itens. O diagnóstico só mostra contagens (`story captured items N of N with N`).

## [1.11.2] - 2026-12-05

### Corrigido
- **Baixar stories** continuava em "nenhuma mídia". O diagnóstico da 1.11.1 mostrou que o id da conta já era encontrado, mas o Instagram respondia **500** em `feed/reels_media` e **404** em `feed/user/{id}/story` (esta saiu). Agora a ordem é:
  1. os itens de story que a própria página já carregou (filtrados pelo usuário);
  2. `feed/reels_media`;
  3. o story aberto, pelo id no endereço (`/stories/usuario/ID/` → `media/{id}/info`);
  4. a mídia que está tocando na tela.
- Destaques usam o mesmo caminho quando `feed/reels_media` não traz itens.

## [1.11.1] - 2026-12-04

### Corrigido
- **Baixar stories** e **Baixar foto de perfil** paravam em "nenhuma mídia". O diagnóstico mostrou `web_profile_info` respondendo **404** no navegador do app, e sem ela o app não tinha o id da conta. Agora o id vem, nesta ordem, dos dados da página aberta, do HTML do perfil (incluindo `profile_id`), da busca do site (`web/search/topsearch`) e, por último, de `web_profile_info`.
- Stories: se `feed/reels_media` não trouxer itens, o app tenta a lista de stories do usuário (`feed/user/{id}/story`).
- Foto de perfil: sem a versão em alta, usa a foto mostrada no cabeçalho do perfil.
- O diagnóstico mostra de onde veio o id (`profile id page/html/search/api/none`) e o status de cada consulta.

## [1.11.0] - 2026-12-04

### Adicionado
- **Stories e destaques** pelo navegador logado. Links `instagram.com/stories/usuario/…`, `…/stories/highlights/ID/` e os curtos `instagram.com/s/…` de destaque passam a abrir no **Instagram no Instatheft**. Lá, **Baixar stories** ou **Baixar destaque** traz todos os itens atuais, consultando a API web (`web_profile_info` → `feed/reels_media`) com a sessão da conta. O alvo é o usuário, não o story da vez, então o avanço automático dos stories não cancela a importação.
- **Foto de perfil** de contas fechadas que você segue: no perfil aberto no navegador, **Baixar foto de perfil** usa a versão em alta (`hd_profile_pic_url_info`), com a foto comum como reserva.
- **Copiar** em cada foto e vídeo: o arquivo vai para a área de transferência (`content://` do próprio app) para colar em outro app. Só o último item copiado fica no cache.

### Alterado
- Fotos e carrosséis de perfis fechados usam o mesmo **Baixar mídias** dos vídeos, já corrigido na 1.10.6.
- O aviso de story sem login agora explica o caminho pelo navegador do app.

## [1.10.6] - 2026-12-04

### Corrigido
- **Baixar mídias** recusava toda mídia do Instagram com login. O diagnóstico da 1.10.5 mostrou a API respondendo com o vídeo (`media type 2 videos 3`), mas todos os endereços recusados como `invalid`. A conferência usava `URL` e `url.searchParams`, objetos do DOM que, no script de conteúdo do Firefox (GeckoView), passam por wrappers e lançavam erro. Agora a conferência é feita só com texto: HTTPS, host `cdninstagram.com`/`fbcdn.net`, extensão e ausência de trechos (`bytestart`/`byteend`). O app continua validando de novo antes de baixar.
- O diagnóstico não perde mais etapas quando a mesma recusa se repete. A extensão agrupa repetições seguidas e envia até 40 etapas.

### Alterado
- **Novidades** em Sobre ficou retrátil: cada versão abre e fecha ao tocar, e só a atual começa aberta. A lista mostra as 5 versões mais recentes, e as anteriores ficam atrás de **Mostrar versões anteriores**.

## [1.10.5] - 2026-12-04

### Corrigido
- Com login, a consulta do post na API web respondia **HTTP 200**, mas **Baixar mídias** terminava em "nenhuma mídia". A extensão lia a resposta com `response.json()`, que no Firefox cria objetos da página, acessados pela extensão através de wrappers (Xray). Agora ela lê o texto e faz `JSON.parse` no próprio contexto.
- A extensão deixou de recusar endereços de mídia com fragmento (`#…`): o fragmento é removido.

### Adicionado
- O diagnóstico do login mostra as etapas da importação: quantos itens vieram da página, da API e do HTML, o tipo de mídia, quantas versões de vídeo e de imagem havia e o motivo de cada recusa (host, extensão, trecho). Ele registra só palavras fixas e números pequenos, nunca endereços, ids ou cookies.

## [1.10.4] - 2026-12-04

### Corrigido
- O download da atualização parava ao rolar a tela **Sobre** ou ao mandar o app para segundo plano. Ele rodava preso ao card da tela, que a lista descarta quando sai de vista, e o Android congela apps em segundo plano. Agora o APK é baixado pelo **DownloadManager** do sistema, com progresso na barra de notificações. O estado fica no app e é retomado se o processo for encerrado. Ao terminar, o app confere o SHA-256, o pacote, a versão e a assinatura antes de abrir o instalador, como antes.

### Alterado
- O diagnóstico do login passa a registrar a resposta da consulta de mídia (`media API HTTP …`) e se **Baixar mídias** encontrou algo. Assim dá para ver por que um post não baixa, ainda sem guardar endereços, cookies ou ids.
- A descrição em Sobre não diz mais "sem login": o login no Instagram é opcional e fica no navegador do app.

## [1.10.3] - 2026-12-04

### Corrigido
- Com login, **Baixar mídias** recarregava a página e não encontrava nada. A página do post logado não traz mais os dados no HTML, porque o site busca a mídia depois, na API web. A extensão agora faz a mesma consulta (`/api/v1/media/{id}/info/`) com a sessão da conta, só para o post aberto, antes de tentar o HTML e o player.
- Vídeos com endereço assinado sem extensão `.mp4` passam a ser aceitos. Segmentos de streaming (`.m4s`, `.mpd`) e trechos com `bytestart`/`byteend` continuam recusados.

### Alterado
- Com um link de post do Instagram no campo, o botão passa a dizer **Abrir este post no Instagram no Instatheft**. É o caminho quando a busca sem login responde "Conteúdo indisponível".

## [1.10.2] - 2026-12-04

### Alterado
- **APK por arquitetura.** O navegador interno (GeckoView) traz cerca de 150 MB de bibliotecas nativas para cada tipo de processador, e o APK único levava as três. Agora cada release tem um APK para `arm64-v8a`, `armeabi-v7a` e `x86_64`, mais o universal como reserva.
- A atualização pelo app escolhe o APK da arquitetura do aparelho e, se não houver, o universal. Nunca baixa o de outra arquitetura.

## [1.10.1] - 2026-12-04

### Corrigido
- Depois de entrar, a publicação aberta no navegador interno mostrava só **Recarregar publicação** e nenhum botão de download. O login termina com navegação interna do Instagram, sem carregar a página de novo, então a extensão que lê a publicação não estava na página. O botão agora é sempre **Baixar mídias**: se a extensão ainda não estiver conectada, o app recarrega a página e importa as mídias assim que ela conectar.

## [1.10.0] - 2026-12-04

### Adicionado
- **Entrar com link do email** nas opções do navegador do Instagram. Em algumas contas, o login pelo site no celular fica voltando para o começo, inclusive no Chrome. O link "Entrar como…" que o Instagram envia por email resolve. Agora dá para colar esse link no Instatheft, e ele abre no navegador interno, onde o Instagram pode pedir um código. O app só aceita links HTTPS do instagram.com, e o link não entra no diagnóstico.

## [1.9.1] - 2026-12-04

### Alterado
- O navegador abre o Instagram aproveitando a sessão existente. Ao entrar, o app preserva a publicação escolhida como destino.

### Adicionado
- As opções do navegador permitem tentar o login na versão para computador e verificar a sessão na página de edição do perfil.
- O diagnóstico do login registra categorias de navegação, bloqueios e respostas HTTP sem incluir credenciais, cookies, códigos ou endereços completos.

## [1.9.0] - 2026-12-04

### Adicionado
- **Instagram no Instatheft** abre o site oficial no navegador interno baseado no Firefox. A conta pode abrir publicações autorizadas e importar as mídias com um botão. O login acontece no site do Instagram. A extensão local lê apenas a publicação aberta a pedido do usuário.

O formulário de login abriu no emulador e a importação foi testada com dados simulados. O login e o download de um perfil privado real ainda aguardam validação.

## [1.8.0] - 2026-12-04

### Adicionado
- **Instagram pelo Chrome** importa fotos e vídeos disponibilizados como arquivos pela publicação aberta, inclusive de perfis privados que aceitaram a sua conta como seguidora. O favorito roda na aba já autenticada e envia apenas endereços de mídia ao app.

## [1.7.0] - 2026-12-04

### Corrigido
- Reels **públicos** com música protegida apareciam como "perfil privado". A incorporação desses Reels vem marcada como `copyright_blocked` e não traz o vídeo, e a consulta GraphQL anônima passou a responder 403. Agora o app lê a **página pública do post** (`/p/{código}/`), que traz o post completo (`xig_polaris_media`) com o vídeo, como um visitante sem login vê.
- Quando o post existe mas nenhuma fonte traz o vídeo, o erro é "Formato inesperado", não mais "perfil privado".

### Removido
- **Login do Instagram** (WebView e importação do `sessionid`). O Instagram bloqueia login em navegadores embutidos em apps, então o recurso não funcionava. O app agora baixa só conteúdo público, sem conta. Na primeira abertura, os cookies do Instagram que tenham ficado da versão antiga são apagados (o WhatsApp Web usa outro perfil de WebView e não é afetado).

## [1.6.0] - 2026-12-04

### Adicionado
- **X (antigo Twitter)**: vídeos, GIFs e fotos de posts públicos. Cole o link (`x.com/usuario/status/…`, `twitter.com/…`, `mobile.twitter.com/…`, `fxtwitter`/`vxtwitter`) ou use *Compartilhar → Instatheft* no X.
- O app usa o endpoint público de incorporação do X (o mesmo dos posts incorporados em sites), sem login. Baixa o MP4 de maior bitrate e as fotos no tamanho original.
- Se o post só citar outro com mídia, baixa a mídia do post citado, com o autor certo.
- Posts de contas protegidas, marcados como sensíveis ou apagados mostram "Post indisponível sem login". O app não tenta contornar.
- Arquivos: `usuario_x_ID[_n].mp4/.jpg`, em `Filmes/Instatheft` e `Imagens/Instatheft`.

## [1.5.0] - 2026-12-04

### Adicionado
- **Atualização pelo próprio app**, como no Stive Stickers. Em **Sobre**, quando houver versão nova, **Baixar e instalar** faz o seguinte:
  - baixa o APK da release do GitHub, mostrando o progresso;
  - confere o SHA-256 publicado (`.apk.sha256`), o pacote, se a versão é mais nova e se a assinatura é a mesma do app instalado;
  - abre o instalador do Android.
- Na primeira vez, o app leva à permissão **Instalar apps desconhecidos** e continua sozinho ao voltar. O Android sempre pede a confirmação final.
- APKs de atualização ficam no cache do app e são apagados na próxima abertura.

## [1.4.0] - 2026-12-04

### Adicionado
- **TikTok**: vídeos públicos, postagens de fotos (carrossel) e o áudio em MP3. Cole o link (`tiktok.com/@usuario/video/…`, `/photo/…`, `embed`) ou um link curto (`vm.tiktok.com`, `vt.tiktok.com`, `tiktok.com/t/`), ou use *Compartilhar → Instatheft* e *Abrir com* no TikTok.
- O app lê o JSON da página pública para celular (`api-data`) e baixa com os cookies que a própria página criou, porque o servidor de vídeo exige esses cookies. Eles ficam só na memória.
- Vídeos privados ou só para amigos mostram "Vídeo privado do TikTok". A verificação anti-robô do TikTok aparece como "Muitas tentativas", e o app não tenta contorná-la.
- Destinos: `Filmes/Instatheft` (vídeo), `Imagens/Instatheft` (fotos) e `Música/Instatheft` (áudio).

## [1.3.6] - 2026-12-03

### Adicionado
- Botão **Salvar** na foto do WhatsApp Web. Ele grava a imagem em `Imagens/Instatheft/WhatsApp`.

### Corrigido
- "Copiar foto" não dava retorno no Android 13+ quando a interface do fabricante não mostrava a prévia da área de transferência. Agora Copiar e Salvar sempre mostram uma confirmação ou um erro, e o diagnóstico registra o resultado.

## [1.3.5] - 2026-12-03

### Corrigido
- Vinculação do WhatsApp Web por código falhava com "Não foi possível conectar o dispositivo". Ao sair para o WhatsApp para digitar o código, o Android (principalmente em Oppo/Realme/Xiaomi) congelava o Instatheft em segundo plano e o WhatsApp Web parava de responder. Agora um serviço curto em primeiro plano (`shortService`, até 3 minutos, com notificação) mantém a sessão ativa, e o renderizador do WebView mantém a prioridade do app.

### Alterado
- O diagnóstico do WhatsApp Web fica sempre ligado, sem precisar recarregar. Ele registra pausas do app e da página em segundo plano (em faixas de tempo) e o início do serviço de vinculação.

## [1.3.4] - 2026-12-03

### Adicionado
- **Conectar sem QR → Diagnóstico** no WhatsApp Web. O modo registra eventos de carregamento, visibilidade, rede e autenticação no WebView. O usuário pode copiar ou compartilhar o registro técnico da sessão.

## [1.3.3] - 2026-12-03

### Alterado
- O guia **Conectar sem QR** abre o WhatsApp ou WhatsApp Business ao lado do Instatheft quando o Android permite tela dividida. A tela web conserva a página aberta ao mudar de tamanho.
- O WhatsApp Web se ajusta à largura da tela para deixar o código e o formulário de vinculação visíveis em telas estreitas.

## [1.3.2] - 2026-12-03

### Corrigido
- Tela escura no WhatsApp Web quando o contêiner da página fica com altura zero. O Instatheft ajusta a altura à área visível do WebView e acompanha o redimensionamento da janela.

## [1.3.1] - 2026-12-03

### Corrigido
- O WhatsApp Web aguarda a interface aparecer antes de encerrar o carregamento. Se a página ficar vazia, o Instatheft recria o navegador e tenta carregar sem o cache HTTP. Se ainda falhar, a tela mostra a opção de recarregar e as versões do Android e do WebView.
- O WebView envia informações de plataforma coerentes com a visualização para computador usada no WhatsApp Web.

## [1.3.0] - 2026-12-03

### Adicionado
- **Copiar foto de perfil do WhatsApp (experimental)**. Em **Status → Copiar foto de perfil**, abra a foto de um contato no WhatsApp Web, pressione a imagem e toque em **Copiar foto** para colocá-la na área de transferência.
- Use **Conectar com número de telefone** no WhatsApp Web para ver o código. Alterne para o WhatsApp e informe o código em **Dispositivos conectados**. Assim o vínculo pode ser iniciado no próprio celular.
- A tela usa uma sessão separada e requer uma versão atualizada do Android System WebView. O formulário por número e a cópia de uma imagem de teste foram verificados no Android 15. A vinculação completa com uma conta real ainda precisa de validação.

## [1.2.0] - 2026-12-03

### Adicionado
- **Foto de perfil do Instagram**: cole o link do perfil (`instagram.com/usuario`) ou o `@usuario`. O app busca a maior versão disponível:
  - página pública do perfil (150 px, sempre como reserva);
  - `web_profile_info` (normalmente 320 px);
  - com sessão, `users/{id}/info` (até 1080 px).

  Funciona também com perfis privados, porque a foto de perfil é pública. Ela entra no histórico e é salva como `usuario_foto_perfil.jpg`.
- **Status do WhatsApp** (nova aba Status):
  - lista as fotos e vídeos de status que o WhatsApp ou o WhatsApp Business já baixou no aparelho;
  - o acesso é dado uma vez à pasta `.Statuses` pelo seletor de pastas do sistema, e o app só lê essa pasta;
  - "Salvar" copia para `Imagens/Instatheft/Status` e `Filmes/Instatheft/Status`, e há "Salvar todos";
  - miniaturas de vídeo com `coil-video`.

## [1.1.6] - 2026-12-03

### Adicionado
- Modo **Debug** na tela de login, com botões Copiar e Enviar. O registro traz:
  - aparelho, versão do Android e da WebView, e User-Agent;
  - cada navegação (página ou quadro, decisão do filtro, redirect), início e fim de página e mudanças de histórico;
  - erros HTTP e de rede da página principal e das URLs de login;
  - nomes dos cookies quando mudam;
  - com a captura ligada, status e campos de resultado (`authenticated`, `status`, `message`, `error_type`, `checkpoint_url`…) das chamadas de login feitas pela página.
- Nunca entram senha, valores de cookies, parâmetros de URL nem corpo das requisições.

## [1.1.5] - 2026-12-03

### Corrigido
- Login em ciclo: entrar → "Não sou um robô" (`auth_platform/recaptcha`) → entrar de novo. O filtro de navegação da WebView valia também para quadros internos (reCAPTCHA do Google) e, ao ver links de app (`intent://`, `instagram://`), recarregava `/accounts/login/`, o que podia interromper a verificação. Agora só a página principal é filtrada, os domínios da Meta e do reCAPTCHA são permitidos e links de app são apenas ignorados.

### Adicionado
- Diagnóstico do login mostra o último link bloqueado (host e caminho).

## [1.1.4] - 2026-12-03

### Corrigido
- Login parava em "Tenha a experiência completa com o app para tablet", sem criar a sessão (`sessionid` ausente). A WebView fingia ser Chrome desktop pelo User-Agent, mas continuava se identificando como Android nos client hints, uma combinação inconsistente. O login e as chamadas autenticadas agora usam o User-Agent real da WebView do aparelho.

### Alterado
- Importar sessão virou uma opção avançada e discreta ("Avançado: importar sessão de um computador"), na tela de login e em Sobre. Saiu do cartão de erro.

## [1.1.3] - 2026-12-03

### Adicionado
- **Importar sessão do navegador**: alternativa quando o login dentro do app não termina (o Instagram às vezes barra logins em WebView). Cole o valor do cookie `sessionid` de um navegador onde você já entrou; o app valida no Instagram antes de salvar e recusa códigos expirados. Disponível na tela de login, em Sobre → Conta do Instagram e no erro de perfil privado.
- Linha de diagnóstico na tela de login: página atual (só host e caminho) e se `sessionid`, `ds_user_id` e `csrftoken` existem. Nunca mostra os valores.

### Corrigido
- O login agora é detectado mesmo quando o Instagram cria a sessão sem mudar de página (checagem periódica dos cookies).

## [1.1.2] - 2026-12-03

### Corrigido
- Login abria a tela "Abrir Instagram" (página de celular sem login) e o botão levava a `intent://applink.instagram.com`, com erro `net::ERR_UNKNOWN_URL_SCHEME`. A WebView de login agora usa User-Agent de Chrome desktop, que abre o formulário direto, e trata links `intent://`/`instagram://` (usa o endereço web de reserva do Instagram ou volta ao formulário).
- O aviso "ative um gerenciador de senhas" aparecia com o gerenciador ligado: a checagem usava `hasEnabledAutofillServices()` (que diz se o próprio app é o serviço) em vez de `isEnabled`.

## [1.1.1] - 2026-12-03

### Adicionado
- Preenchimento automático no login do Instagram com o gerenciador de senhas do sistema (Google, Samsung Pass, Bitwarden, 1Password…): a WebView é marcada para autofill e o campo de usuário já abre focado, então a conta salva aparece como sugestão.
- Aviso na tela de login quando nenhum gerenciador de senhas está ativo, com o caminho nas Configurações.

## [1.1.0] - 2026-12-03

### Adicionado
- Download de posts de perfis privados que você segue, com login opcional na sua conta do Instagram.
- Login no site oficial do Instagram dentro do app (WebView): o app guarda só os cookies da sessão, nunca a senha. Botão "Sair da conta" apaga a sessão.
- Cartão "Conta do Instagram" em Sobre e botão "Entrar com Instagram" no erro de perfil privado; depois do login a busca é refeita automaticamente.
- Novos erros: "Sem acesso a este post" e "Sessão expirada", e detalhe técnico (ex.: `HTTP 403`) para relatar problemas.

## [1.0.1] - 2026-12-03

### Corrigido
- Reels e vídeos públicos apareciam como "Conteúdo indisponível". A página de incorporação do Instagram passou a exigir os cabeçalhos de carregamento em `<iframe>` (`Sec-Fetch-*`); sem eles devolvia uma página de erro.

## [1.0.0] - 2026-12-03

### Adicionado
- Primeira versão pública do Instatheft.
- Download de fotos, vídeos, Reels, IGTV e carrosséis de perfis públicos.
- Extração direta no aparelho (página de incorporação + GraphQL público), sem servidor intermediário.
- Receber links pelo botão Compartilhar do Instagram e pelo "Abrir com".
- Progresso por item e downloads em segundo plano via DownloadManager (`Imagens/Instatheft` e `Filmes/Instatheft`).
- Histórico local, tema claro/escuro/sistema e layout responsivo para celular e tablet.
- Tela Sobre com dados do desenvolvedor, novidades da versão e verificação de atualizações pelo GitHub.
- Interface em português (Brasil) e inglês.

[1.13.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.13.1
[1.13.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.13.0
[1.12.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.12.1
[1.12.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.12.0
[1.11.7]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.7
[1.11.6]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.6
[1.11.5]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.5
[1.11.4]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.4
[1.11.3]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.3
[1.11.2]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.2
[1.11.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.1
[1.11.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.11.0
[1.10.6]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.6
[1.10.5]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.5
[1.10.4]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.4
[1.10.3]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.3
[1.10.2]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.2
[1.10.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.1
[1.10.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.10.0
[1.9.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.9.1
[1.9.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.9.0
[1.8.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.8.0
[1.7.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.7.0
[1.6.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.6.0
[1.5.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.5.0
[1.4.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.4.0
[1.3.6]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.6
[1.3.5]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.5
[1.3.4]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.4
[1.3.3]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.3
[1.3.2]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.2
[1.3.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.1
[1.3.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.3.0
[1.2.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.2.0
[1.1.6]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.6
[1.1.5]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.5
[1.1.4]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.4
[1.1.3]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.3
[1.1.2]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.2
[1.1.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.1
[1.1.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.0
[1.0.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.0.1
[1.0.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.0.0
