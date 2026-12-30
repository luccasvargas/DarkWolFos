# DarkWolFos

Launcher e camada de sistema nativo Android TV minimalista (inspirado no tvOS / Apple TV), projetado sob medida para revitalizar TV Boxes **Amlogic S905D / S905X** (como a **SuperTV Black X** — placa `HAM905D1T2-A` / `p231` com `Realtek RTL8723BS`) rodando **Android TV 9 (API 28) com Root**.

## Destaques da v3.0.0

- **Navegação Minimalista (tvOS Style):** Barra superior enxuta (`Inicio | Cinema | Loja`) com acesso rápido a **Wi-Fi**, **Atualização OTA via GitHub (`↻`)**, **Configurações (`⚙`)**, **Energia (`⏻`)** e **Relógio sincronizado via NTP/HTTP (`America/Sao_Paulo`)**.
- **Favoritos 100% Editáveis & Banners Reais:** Adicione, remova e reordene livremente seus apps favoritos segurando `OK`, exibindo os banners 16:9 oficiais (`Leanback`) e ícones originais dos aplicativos.
- **Geometria Responsiva Zero-Overscan:** Grade de 5 colunas calculada dinamicamente com margem de segurança de 5,5% para eliminar cortes nas bordas da TV.
- **Loja Visual em 2 Cliques:** Catálogo com 14 aplicativos essenciais para TV (SmartTube, Stremio TV, CloudStream 3, Netflix TV Box, Max, Prime Video, Apple TV+, Disney+, Kodi 21, Downloader, Send Files to TV, VLC, Aurora Store e Instalador por Link) com download direto e instalação silenciosa via Root (`pm install -r`).
- **Vitrine Cinema Offline-First:** Catálogo atualizado de lançamentos com cache local em JSON, reconexão automática pós-boot e filtros instantâneos sem perda de foco no controle remoto.
- **Controle de Hardware & Boot via Root:**
  - Substituição direta do splash estático Amlogic (`darkwolf_logo.img` RGB565 `AML_RES!`) na partição `/dev/block/logo` e animação de abertura (`bootanimation.zip`) baixados direto do GitHub Releases.
  - Modo **Standby HDMI (`KEYCODE_SLEEP`)** sem loop de reinicialização no microcontrolador `bl301` (`p231`).
  - Controle de polaridade do LED frontal (`/sys/class/leds`) e limpeza automática de bloatwares da ROM base.
- **OTA Direto pelo GitHub Releases:** Atualizações futuras em 1 clique pelo botão `↻` consultando `https://api.github.com/repos/luccasvargas/DarkWolFos/releases/latest`.

## Compilação Local (Windows + Android SDK Build-Tools 35)

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build_apk.ps1
```
