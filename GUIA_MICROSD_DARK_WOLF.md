# Guia Definitivo — Android 9 + DarkWolFos na SuperTV Black X (MicroSD F:)

## Hardware 100% Confirmado (Raio-X Real da Sua Box)
- **Processador / Placa:** `Amlogic S905D` — Board **`p231`** (Meson GXL)
- **Chip Wi-Fi / Bluetooth EXATO:** **`Realtek RTL8723BS`** (`024c:b723`, driver `rtl8723bs`)
- **Memória Real:** 2 GB RAM DDR3 / 16 GB eMMC
- **Cartão MicroSD detectado no PC:** Unidade **`F:`** (128 GB em `exFAT` — precisa de partição **`FAT32`** para o boot da Amlogic!)

---

## Parte 1 — Qual ROM Android 9 Baixar (Sem Errar o Wi-Fi!)

Com o chip **`Realtek RTL8723BS`** confirmado, escolha **UMA** das duas ROMs Android 9 abaixo (ambas rodam liso na sua placa):

### Opção 1 (Recomendada): **slimBOXtv Android 9 (ATV)**
1. Acesse no Chrome (use Traduzir para Português): `https://slimboxtv.ru`
2. Vá em **Amlogic S905X** → **Universal (Универсальная)**
3. Escolha a variante **`ATV`** com suporte **`Rtl All`** (que inclui o driver `rtl8723bs`!).
4. Extraia o arquivo `.img` do `.7z` / `.zip`.
   - *Vantagem:* já vem com **Root em 1 clique** nas configurações (`slimBOXtv settings → Root`), então você aplica o nosso **Boot Animado `DarkWolFos`** com 1 clique!

### Opção 2 (Alternativa estilo Mi Box): **Aidan's ROM v9 (S905X / ATV 9)**
1. Acesse: `https://aidansrom.com` (ou AndroidFileHost de *Aidan Macgregor* → pasta `S905X` → `v9`)
2. Baixe exatamente a variante **`(Realtek RTL & SSV)`** ou **`Universal RTL & BCM`** (compatível com **`RTL8723BS`**).

*(Aviso honesto: ROMs Android 9 genéricas desativam a entrada de antena coaxial terrestre ISDB-T; tudo por internet — SmartTube, UniTV, Netflix, Prime, Apple TV e DarkWolF Cinema — funciona normalmente).*

---

## Parte 2 — Preparar o Cartão MicroSD `F:` (128 GB exFAT → FAT32)

> **IMPORTANTE:** O bootloader do Amlogic S905D **não lê `exFAT`** no boot. Como o seu cartão `F:` é de 128 GB (`exFAT`), crie uma partição **`FAT32` de 8 GB ou 16 GB** (ou use o *Burn Card Maker* com `To Partition and Format`). Depois que a TV Box terminar a atualização, você pode apagar a partição e restaurar os 128 GB inteiros de volta no Windows!

1. Baixe o **Amlogic Burn Card Maker v2.0.3** (ou v2.0.2).
2. Abra o **`Burn_Card_Maker.exe`**. Se abrir em chinês, clique no menu do canto superior esquerdo (segunda opção) → **English**.
3. Em **Choose Disk**, escolha **`F:`** (o seu MicroSD).
4. Marque:
   - `[x]` **To Partition and Format**
   - `[x]` **erase_flash** (Normal Erase)
   - `[x]` **erase_bootloader** *(necessário na primeira troca de Android 7.1 → Android 9)*
   - `[x]` **Reboot**
5. Clique em **Open**, selecione o arquivo **`.img`** da slimBOXtv/Aidan's ROM extraído.
6. Clique em **Make** e aguarde a mensagem **"Success"**. Ejete `F:` com segurança.

---

## Parte 3 — Instalar o Android 9 na SuperTV Black X via MicroSD

1. **Tire a TV Box da tomada** (cabo de energia desconectado), mantendo só o **HDMI** na TV.
2. Insira o **MicroSD preparado** no slot lateral da box.
3. Enfie um **palito de dente** no furinho de **Reset** no centro da tampa inferior (ou dentro da entrada P2 `AV`) até sentir o **clique** e **mantenha pressionado**.
4. **Sem soltar o palito**, conecte a **fonte de energia** na box.
5. Segure por ~8 a 12 segundos até aparecer o robô/barra de gravação na TV — **solte o palito**.
6. Aguarde chegar em **100%** (não tire da tomada!). Assim que concluir ou reiniciar, **retire o MicroSD** da box.
7. A primeira inicialização do Android 9 leva de **4 a 8 minutos** (é normal).

---

## Parte 4 — Instalar o `DarkWolFos.apk` v2.0 + Boot Animado `DarkWolFos`

1. Copie do seu PC (`Desktop\DarkWolf_Kit`) para o pendrive:
   - **`DarkWolFos.apk`** *(v2.0 — visual Apple TV full-bleed + Vitrine Cinema + Loja + Arquivos + Limpador)*
   - **`bootanimation.zip`** *(abertura minimalista flat design `DarkWolFos` 1080p)*
   - *(Opcional: seu `.apk` da **UniTV**)*
2. Instale o **`DarkWolFos.apk`** na box e defina **DarkWolFos → Sempre** como Tela Inicial.
3. Para ativar o **Boot Animado `DarkWolFos`** no lugar de "Android":
   - Na slimBOXtv: **Configurações → slimBOXtv settings → Root** → ativar.
   - Abra **DarkWolFos → Sistema → Instalar Boot Animado DarkWolFos (Root)** → conceda permissão Superuser → reinicie a box!
