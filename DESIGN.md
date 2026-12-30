# DESIGN.md — Dark Wolf OS (TV Launcher & App Hub)

## 1. Âncora de Domínio

1. **Humano real:** Luccas (Dark Wolf) no sofá, à noite ou em sala de estar, a ~2–3 metros de uma TV 1080p, com um controle remoto simples (setas D-Pad + OK + Voltar) ou mouse USB — quer abrir um filme, YouTube sem anúncios, UniTV ou baixar um app novo em 2 cliques, sem anúncios na tela inicial.
2. **Verbo principal:** **Escolher e abrir** (em menos de 3 segundos nos primeiros 6 cartões do topo — SmartTube, UniTV, Netflix, Prime Video, Apple TV, Loja).
3. **Textura sensorial:** **Sala de cinema privada em obsidiana e titânio escovado** (inspirada no minimalismo silencioso do Apple TV / tvOS): fundo quase-preto profundo com vinheta atmosférica única vinda da arte/emblema focado, tipografia sem-serifa geométrica nítida a 3 metros de distância, cartões limpos de proporção 16:10 que elevam suavemente ao receber foco do controle remoto.
4. **Única ousadia:** O **Top Shelf Cinematográfico Dark Wolf** — a barra superior respirando em silêncio com o emblema titânio `DARK WOLF`, relógio e um único palco de destaque onde o cartão focado ganha halo luminoso frio (`#E8EEF5`) e elevação sutil, iluminando discretamente a cena sem nenhuma poluição visual.

---

## 2. Paleta de Tokens (Domínio Dark Wolf)

| Token | Hex | Uso |
| :--- | :--- | :--- |
| `--obsidiana` | `#05070A` | Fundo principal da sala de cinema (tela toda) |
| `--ardosia` | `#11151C` | Superfície de cartões de apps e painéis em repouso |
| `--titanio` | `#1B222D` | Superfície elevada / barra de utilitários / modal |
| `--gelo` | `#F2F5F9` | Tipografia principal, foco ativo e contraste alto em TV |
| `--neblina` | `#8A96A8` | Metadados discretos (relógio, subtítulos, status) |
| `--prata-foco` | `#D8E4F2` | Borda/halo luminoso de foco do controle remoto (D-Pad) |
| `--lobo-sinal` | `#4E9AF1` | Único acento funcional para progresso de download e ação primária |

---

## 3. Tipografia (Leitura a 3 metros em TV 1080p)

- Família nativa limpa sans-serif (`sans-serif-light` para relógio/título de palco, `sans-serif-medium` para nomes de apps e ações, `sans-serif` para descrições curtas) — zero sobrecarga de fontes pesadas no Mali-450.
- Escala mínima de TV (1080p = `1280x720 dp`):
  - **Marca / Título de Tela:** `22sp` medium, tracking `+0.14em` (discreto no canto superior esquerdo).
  - **Relógio:** `24sp` light (`--gelo`), canto superior direito.
  - **Nome do App no Cartão:** `15sp` medium (`--gelo` no foco, `#C6D0DC` em repouso).
  - **Subtítulo / Status:** `12sp` regular (`--neblina`).

---

## 4. Estratégia Única de Profundidade

- **Superfícies tonais + elevação no foco do D-Pad** (`scale 1.07` + borda luminosa `--prata-foco` de `2.5dp`).
- Sem empilhar glassmorphism pesado, sombras multi-camada nem gradientes arco-íris (mantém **60 fps cravados** na GPU Mali-450 MP do Amlogic S905D/X).

---

## 5. Layout e Wireframe (1280x720 dp — TV 1080p)

Alinhamento horizontal firme à esquerda com margem segura de overscan de TV (`48dp` laterais, `32dp` topo/base):

```text
+-------------------------------------------------------------------------+
| [Lobo] DARK WOLF               [RAM 1.2GB] [Limpar] [Arquivos]   22:55  |
|-------------------------------------------------------------------------|
|                                                                         |
|  [  SmartTube  ] [   UniTV   ] [  Netflix  ] [ Prime Video ] [Apple TV] |
|  (Top Shelf estilo Apple TV — 5 cartões grandes 16:10 + Loja Dark Wolf) |
|                                                                         |
|-------------------------------------------------------------------------|
|  Central & Utilitários                                                  |
|  [ Loja de Apps ]  [ Arquivos & APKs ]  [ Limpar Cache ]  [ Raio-X TV ] |
|                                                                         |
|  Todos os Aplicativos                                                   |
|  [ App ] [ App ] [ App ] [ App ] [ App ] [ App ] ...                    |
+-------------------------------------------------------------------------+
```

---

## 6. O que este app NUNCA faz (Blindagem Anti-Clichê)

1. **Nunca exibe banners de propaganda, recomendações de streaming patrocinadas ou notícias na Home.**
2. **Nunca usa neon roxo/ciano/verde-ácido gamer nem estética "hacker" — o lobo é titânio cinematográfico minimalista.**
3. **Nunca esconde o foco do controle remoto:** qualquer elemento navegável precisa ter borda clara `--prata-foco` e escala imediata ao mover o D-Pad.
4. **Nunca usa jargão técnico no fluxo normal do usuário** (o diagnóstico técnico da placa fica guardado dentro de `Raio-X TV` para a hora de gravar a ROM, sem poluir a tela principal).
5. **Nunca quebra se um app não estiver instalado:** clicar em *Netflix*, *Prime Video*, *Apple TV*, *SmartTube* ou *UniTV* quando ainda não instalado abre diretamente a tela de instalação guiada daquele app na **Loja Dark Wolf**.

---

## 7. Auditoria Passada B (Anti-Clichê)

- **Teste de unicidade:** A composição de palco Apple TV em obsidiana/titânio, sem banners de propaganda, com os 5 apps exatos do usuário no Top Shelf + instalador direto em 1 clique + painel técnico de placa Amlogic integrado foi desenhada exclusivamente para esta TV Box Dark Wolf.
- **Corte pela Regra da Chanel:** Removidos badges flutuantes ("NOVO", "HD", "OFFLINE") de cima dos cartões e removida barra lateral fixa — tudo vive numa única linha superior limpa e no Top Shelf arejado.
