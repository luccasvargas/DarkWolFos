# DESIGN.md — DarkWolFos v4.0 (Cinema-First TV OS & Intelligent Curated Hub)

## 1. Âncora de Domínio

1. **Humano real:** Luccas (`DarkWolF`) no sofá a ~2,5–3 metros da TV 1080p, navegando pelo D-Pad do controle remoto USB/IR. Quer escolher um filme ou série realmente bom (nota IMDb real, filtrando múltiplos gêneros + streaming de origem como Apple TV+, Netflix, Prime, Max, Disney+, sem desenhos misturados nos filmes adultos), abrir direto na UniTV, retomar o que viu por último e acessar no máximo 5 favoritos fixos na tela inicial sem nada cortando nas bordas.
2. **Verbo principal:** **Filtrar, descobrir e assistir** (em segundos, com precisão cirúrgica e zero poluição visual).
3. **Textura sensorial:** **Sala de projeção Apple TV em obsidiana fosca e alumínio anodizado** — superfícies escuras tonais (`#0A0B0E` -> `#14171E` -> `#1F2430`), ícones vetoriais geométricos desenhados em `Canvas` (nunca glifos Unicode quebrados pela fonte antiga do Android 9), foco luminoso branco-gelo com respiro anti-clipping (`clipChildren=false` + `clipToPadding=false`).
4. **Única ousadia:** O **Top-Sheet Deslizante de Curadoria Cinematográfica** — ao acionar *Filtro Personalizado* no Cinema, uma gaveta editorial desce suavemente do topo com multi-seleção combinada (*Streaming × Estilos × Nota IMDb × Exclusão de Animações*) mostrando a contagem de títulos em tempo real antes mesmo de fechar o painel.

---

## 2. Paleta de Tokens (Domínio DarkWolFos)

| Token | Hex | Uso |
| :--- | :--- | :--- |
| `--obsidiana` | `#08090C` | Fundo principal profundo da sala |
| `--grafite-card` | `#14171E` | Cartões, pílulas em repouso e gaveta de filtros |
| `--titanio-elevado` | `#1F2430` | Superfície selecionada / chips ativos secundários |
| `--gelo-foco` | `#F5F7FA` | Foco ativo do controle remoto (D-Pad) e tipografia primária |
| `--neblina` | `#8A92A0` | Subtítulos, anos e metadados secundários |
| `--ouro-imdb` | `#F5C518` | Selo funcional exclusivo para nota real do IMDb (`★ 8.2`) |
| `--sinal-ativo` | `#3B82F6` | Indicador de chip multi-selecionado no filtro personalizado |

---

## 3. Tipografia & Iconografia Vetorial (Android 9 Safe)

- **Proibido depender de glifos Unicode raros (`⏻`, `⚙`, `↻`, `♥`)** que viram `☒` (tofu) na fonte Roboto do Android 9 (`slimBOXtv`). Todos os ícones de sistema e cinema (`Power`, `Settings`, `Refresh`, `Search`, `Heart`, `Sliders`, `Star`) são renderizados via **`VectorIconDrawable` nativo em `Canvas` com `Paint.ANTI_ALIAS_FLAG`** e traço uniforme de `1.8dp` que muda dinamicamente de branco (`#F5F7FA`) para preto-obsidiana (`#050608`) quando o botão recebe foco.
- Escala de leitura a 3 metros (`1280x720 dp`):
  - **Título Hero:** `28sp` bold
  - **Cabeçalhos de Seção / Gaveta:** `15sp` bold
  - **Pílulas de Navegação & Filtros:** `13sp` medium
  - **Metadados & Notas IMDb no Pôster:** `11.5sp` medium

---

## 4. Layout & Regras Estritas de Geometria Zero-Corte

1. **Overscan Safe Area:** `sidePad = max(56dp, 5.5% * largura)` em ambos os lados.
2. **Anti-Clip em Zoom de Foco:** Todo `LinearLayout` / `FrameLayout` que contém botões com `scaleX/scaleY` (`btnRow`, `info`, `row`, `favRow`, `cinemaToolbar`) recebe obrigatoriamente `setClipChildren(false)` e `setClipToPadding(false)` para jamais chanfrar o lado esquerdo do primeiro botão branco focado.
3. **Favoritos da Home Cravados em 5 Slots (`MAX_FAVORITES = 5`):**
   - Nunca usa `HorizontalScrollView` vazando um 6º cartão cortado pela direita.
   - Exibe uma linha fixa de **no máximo 5 colunas (`col5Width`)**, idêntica à grade inferior. Se houver menos de 5 favoritos, o próximo slot livre exibe `+ Adicionar`; se já houver 5, permanece cravado nos 5 cartões alinhados milimetricamente.
4. **Arquitetura Cinema-First v4.0 (`Cinema | Aplicativos | Loja`):**
   - O sistema inicia diretamente na aba **`Cinema`** com o destaque **Continuar Assistindo** (a série ou filme que o usuário está vendo agora, já com sinopse traduzida em `pt-BR` e retomada rápida via `MyRecordActivity` da UniTV).
   - A aba **`Aplicativos`** (2ª aba) concentra exclusivamente os 5 Favoritos fixos e a grade limpa de 5 colunas de aplicativos instalados.
   - As 5 guias editoriais do Cinema seguem a ordem **`Filmes | Series | Kids | Sugestoes | ♥ Favoritos`**:
     - **`Kids`** substitui temas adultos pelo seletor direto **`Todos | Filmes Infantis | Desenhos de Episodios (Series)`**.
     - **`Sugestoes` (Assinatura Ouro Champagne VIP `#FFDF73` / `#F5B700`):** pílula destacada em dourado brilhante com ícone vetorial `SPARKLE` (`✦`) mesmo em repouso, e layout editorial **Bento Widescreen 16:9** exclusivo (zero capinhas pequenas): **Super Card Nº 1 Full-Width (`848x244dp`)** com cena HD 16:9 e botões diretos, **Vitrine Dupla Panorâmica (`#2` e `#3` em 2 colunas largas `416x216dp`)** e **Trilhas Temáticas em 3 colunas Widescreen 16:9 (`272x164dp`)**.

```text
+-------------------------------------------------------------------------+
| [Filmes] [Séries] [Kids] [♥ Favoritos]    [🔍 Buscar] [Mais Atuais] [☰ Filtros] |
|-------------------------------------------------------------------------|
|  ▼ GAVETA DESLIZANTE (quando Filtro Personalizado é aberto):            |
|  Streaming (multi): [Todos] [Apple TV+] [Netflix] [Prime] [Max] [Disney+]|
|  Estilos (multi):   [Suspense] [Drama] [Ficção] [Ação] [Terror] [Comédia]|
|  Nota IMDb mínima:  [Qualquer] [★ 5+] [★ 6+] [★ 7+] [★ 8+] [★ 8.5+]     |
|  Opções:            [✓ Ocultar Desenhos/Animações]                      |
|                     [ Ver X resultados ]   [ Limpar Filtros ]           |
|-------------------------------------------------------------------------|
|  [Pôster ★8.4] [Pôster ★8.1] [Pôster ★7.9] [Pôster ★8.6] [Pôster ★7.7]  |
|  Netflix        Apple TV+     Prime Video   Max           Apple TV+     |
+-------------------------------------------------------------------------+
```

---

## 5. O que este app NUNCA faz

1. **Nunca vaza cartões cortados na borda esquerda ou direita** (zero `HorizontalScrollView` nos Favoritos da Home ou nas barras principais do Cinema).
2. **Nunca usa caracteres Unicode sem suporte no Android 9** para ícones de interface.
3. **Nunca mistura desenhos animados na navegação de Filmes/Séries adultos** quando a proteção *Ocultar Desenhos* está ativa (desenhos vivem na aba dedicada **Kids**).
4. **Nunca perde o histórico do usuário:** abrir qualquer título pelo botão *Assistir na UniTV* salva automaticamente o item em **Vistos por Último (UniTV)** dentro da visão de Favoritos do Cinema.
