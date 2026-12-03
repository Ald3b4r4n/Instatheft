# Changelog

Todas as mudanças relevantes do Instatheft ficam registradas aqui.
O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e o projeto usa [SemVer](https://semver.org/lang/pt-BR/).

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

[1.1.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.1
[1.1.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.1.0
[1.0.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.0.1
[1.0.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.0.0
