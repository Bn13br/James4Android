# James4Android

Equalização de áudio de todo o sistema **sem root** para Android, juntando dois motores num só app:

- **JamesDSP**: o motor de [RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP) (libjamesdsp), com a mesma lista de efeitos.
- **ViPER4Android FX**: a interface Material 3 do projeto [likelikeslike/ViPER4Android](https://github.com/likelikeslike/ViPER4Android) e o motor ViPERFX ([ViPERFX_RE](https://github.com/likelikeslike/ViPERFX_RE)).

Cada motor tem a **sua própria tela**, o seu botão liga/desliga e os seus presets, e funciona sozinho. Com os dois ligados, o
áudio passa pelos dois em cadeia (a ordem é escolhida no app).

> Status do projeto: o código nativo (ViPER, JamesDSP e a cadeia) é testado no PC; o app Android compila no GitHub Actions.
> O comportamento no celular ainda depende de teste real.

## Como funciona

```
apps ──(captura de reprodução, MediaProjection)──> AudioRecord
     ──> [JamesDSP e/ou ViPERDSP, na ordem escolhida] ──> AudioTrack
```

O som original de cada app é silenciado com um efeito `DynamicsProcessing` (ganho -200 dB) na sessão dele; a captura
já pegou o som antes disso. A saída do James4Android não pode ser capturada de novo, então não há laço de realimentação.
É o mesmo princípio do RootlessJamesDSP.

## Primeiro uso

1. Instale o APK e abra o app.
2. **Permissões com Shizuku (recomendado):** abra o Shizuku e inicie o serviço. No James4Android, toque em ⓘ (Status) →
   *Permitir este app no Shizuku*. O app se concede sozinho DUMP (ler as sessões de áudio), microfone e notificações, e
   também libera a captura sem pedir a escolha de tela. Sem Shizuku, use um computador:
   `adb shell pm grant com.bn13br.james4android android.permission.DUMP`.
   Sem DUMP/Shizuku a captura funciona, mas você ouve o som original junto com o processado.
3. Escolha o motor no topo (**ViPER | JamesDSP**) e toque no botão de ligar. O Android pede uma confirmação de gravação:
   o app pede a tela padrão, então **não há** a escolha "compartilhar um app / tela inteira"; é só confirmar. O microfone é
   exigido pelo Android para capturar a reprodução, e nenhum áudio do microfone é usado.

## Telas

- **ViPER**: igual ao ViPER4Android original (volume, compressores, graves, clareza, DDC, equalizador IIR, dynamic EQ,
  convolver, surround, reverb e outros), com presets e perfis por dispositivo.
- **JamesDSP**: cartões de efeitos que abrem uma tela de detalhe com o liga/desliga de cada um, como no RootlessJamesDSP:
  controle de saída (ganho e limitador), reforço de graves, equalizador de 15 bandas, compander multibanda, reverb,
  alargamento estéreo, crossfeed, válvula, convolver, DDC, EQ gráfico (AutoEQ) e programação ao vivo (scripts EEL2, com console).
  Presets nomeados (salvar, carregar, apagar) e exportar/importar todos os ajustes em JSON.
- **AutoEQ pela rede**: no EQ gráfico do JamesDSP, o botão de busca pesquisa fones no banco do AutoEQ (repositório público do AutoEQ no GitHub; também aceita um servidor próprio do AutoEqApi), baixa a curva e a salva na pasta `GraphicEQ`, já selecionada.
- **Presets de equalizador**: o ViPER traz presets prontos (Acústico, Rock, Pop, Jazz, Dance, Eletrônico, Hip-hop, Metal,
  Latino, Piano, Loudness, Lounge e outros); o EQ de 15 bandas do JamesDSP tem a mesma lista em um menu.
- **Taxa de processamento adaptativa**: no modo automático o app usa a taxa nativa do aparelho (44,1 kHz em básicos, 96 kHz ou mais
  em aparelhos hi-res); também dá para escolher 44,1/48/96/192 kHz (com queda automática se o Android recusar). O status mostra
  a taxa interna, a do mixer do sistema e o dispositivo de saída. Os efeitos do ViPER (inclusive surround de fone, LUFS e DDC) funcionam em qualquer taxa; o JamesDSP reamostra internamente para 44,1/48 kHz.
- **Status (ⓘ)**: motores ligados, ordem da cadeia (JamesDSP→ViPER ou ViPER→JamesDSP), estado da captura, taxa e buffer,
  Shizuku, lista dos apps processados e dos que bloqueiam a captura, e reiniciar a captura.

## Atalhos (Configurações rápidas)

Há três blocos para adicionar ao painel de configurações rápidas: **James4Android** (liga/desliga ViPER e JamesDSP juntos),
**ViPER** e **JamesDSP** (um motor cada). Se a captura de áudio não estiver ativa, o Android pede a permissão por uma notificação.

## Idiomas

Português (Brasil) e inglês, conforme o idioma do sistema. Qualquer outro idioma usa inglês.

## Pastas compartilhadas

Os arquivos do usuário ficam em `Android/data/com.bn13br.james4android/files/` e **valem para os dois motores**:

| Pasta       | Conteúdo                                   | Usada por                              |
|-------------|--------------------------------------------|----------------------------------------|
| `DDC`       | arquivos `.vdc` (correção de fone)         | DDC do ViPER e DDC do JamesDSP         |
| `Kernel`    | respostas ao impulso `.wav` / `.irs`       | convolver do ViPER e do JamesDSP       |
| `GraphicEQ` | textos `GraphicEQ:` do AutoEQ              | EQ gráfico do JamesDSP                 |
| `Liveprog`  | scripts `.eel`                             | programação ao vivo do JamesDSP        |

Importar um arquivo em qualquer um dos motores (mantém o nome original) o deixa disponível no outro; também dá para copiar
arquivos para essas pastas com um gerenciador de arquivos, e eles aparecem sozinhos na lista. Apagar um arquivo o apaga para os dois.
O convolver do JamesDSP só lê WAV (PCM 8/16/24/32 bits ou float).

## Limitações (do Android, não do app)

- Apps que proíbem a captura (Spotify, Chrome etc.) não podem ser processados.
- Latência próxima do tamanho do buffer (padrão 2048 quadros ≈ 43 ms; ajustável em Status). Com os dois motores ligados, o uso de CPU soma.
- A projeção de mídia precisa ser autorizada de novo se o sistema ou você a encerrar.
- Dois apps de áudio sem root rodando ao mesmo tempo (por exemplo o RootlessJamesDSP oficial junto com este) não se
  encadeiam: cada um captura o som original e toca a sua cópia. Por isso os dois motores estão no mesmo app.
- Outros apps que usam `DynamicsProcessing` (como o Wavelet) conflitam com o silenciamento dos originais.

## Compilar

Requisitos do projeto principal: AGP 9.4 / Gradle 9.7 / Kotlin 2.4 / JDK 21 / compileSdk 37 / NDK 28.2 / CMake 3.22 (somente arm64-v8a).

- **GitHub Actions**: o workflow `Build James4Android APK` gera o APK de debug como artefato.
- **No PC**: `./gradlew assembleDebug`.
- **No celular (Code on the Go / AndroidIDE)**: use uma versão com ferramentas mais antigas, se o ambiente não aguentar estas
  (AGP 8.9 / Gradle 8.11 / Kotlin 2.2 / JDK 17 / compileSdk 36).

Teste dos motores no PC (ViPER, JamesDSP e a cadeia), sem Android:

```
cmake -S app/src/main/cpp -B /tmp/vt -DVIPER_HOST_TEST=ON && cmake --build /tmp/vt && /tmp/vt/viper_host_test
```

## Créditos e licença

- ViPER4Android FX, interface e organização do projeto: [likelikeslike/ViPER4Android](https://github.com/likelikeslike/ViPER4Android) e [ViPERFX_RE](https://github.com/likelikeslike/ViPERFX_RE).
- libjamesdsp e o método sem root: [timschneeb/RootlessJamesDSP](https://github.com/timschneeb/RootlessJamesDSP).
- Integração do Shizuku: [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku).

O projeto mistura código GPL-3 e, portanto, também é distribuído sob a **GPL-3** (veja `LICENSE`).

## APK assinado (publicação)

O workflow gera sempre o APK de debug. Se os quatro *secrets* abaixo existirem no repositório
(Settings → Secrets and variables → Actions), ele também gera o **APK de release assinado**
(artefato `james4android-release-signed`) e confere a assinatura com o `apksigner`:

| Secret | Conteúdo |
| --- | --- |
| `KEYSTORE_BASE64` | arquivo `.jks` em base64 (`base64 -w0 james4android-release.jks`) |
| `KEYSTORE_PASSWORD` | senha do arquivo da chave |
| `KEY_ALIAS` | apelido da chave (`james4android`) |
| `KEY_PASSWORD` | senha da chave |

Guarde o `.jks` e as senhas em lugar seguro: sem a mesma chave não é possível atualizar o app já instalado.
O arquivo `.jks` nunca deve ir para o repositório (já está no `.gitignore`).

## Notificações

O app só mostra a notificação "Toque para iniciar" quando você aciona um atalho (tile) e o Android precisa da permissão de
captura de tela. Ao ligar o celular ou abrir o app ele não notifica sozinho; a opção "Iniciar com o sistema" fica desligada
por padrão.
