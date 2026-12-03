# Changelog

Todas as mudanças relevantes do Instatheft ficam registradas aqui.
O formato segue [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/) e o projeto usa [SemVer](https://semver.org/lang/pt-BR/).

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

[1.0.1]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.0.1
[1.0.0]: https://github.com/Ald3b4r4n/Instatheft/releases/tag/v1.0.0
