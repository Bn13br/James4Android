# ViPER4Android Rootless

Roda **sem root**, no mesmo modelo do RootlessJamesDSP, com **dois DSPs em cadeia**:

```
apps ──(captura de reprodução / MediaProjection)──> AudioRecord
     ──> [JamesDSP e/ou ViPERDSP, na ordem escolhida] ──> AudioTrack
```

O áudio original de cada app é silenciado com um efeito `DynamicsProcessing`
(ganho de entrada -200 dB) na sessão dele; a captura pega o som antes disso.

## Uso
1. Instale o APK e abra o app.
2. **Permissões, com Shizuku (recomendado):** abra o Shizuku, inicie o serviço, depois no app
   toque em ⓘ (Status) → "Permitir este app no Shizuku". O app se concede sozinho DUMP,
   microfone e notificações. Sem Shizuku: `adb shell pm grant com.llsl.viper4android android.permission.DUMP`.
   Sem DUMP/Shizuku a captura funciona, mas você ouve o som original junto com o processado.
3. Escolha o motor no topo (ViPER | JamesDSP). Cada um tem sua própria tela, botão liga/desliga e
   presets, e funciona sozinho; se os dois estiverem ligados, rodam em cadeia. Ligue e aceite "gravar/transmitir". O microfone é exigido pelo Android para capturar a reprodução;
   nenhum áudio do microfone é usado.

## Telas
- **Status (ⓘ):** motores ligados, ordem da cadeia (James→ViPER ou ViPER→James), estado da captura,
  taxa/buffer, Shizuku, lista de apps processados e dos que bloqueiam a captura, reiniciar captura.
- **JamesDSP (aba no topo):** tela própria, como a do ViPER: botão liga/desliga, presets (salvar/carregar/apagar) e status.
  Efeitos: ganho/limitador, bass boost, equalizador de 15 bandas, compander multibanda,
  alargamento estéreo, crossfeed, reverb, válvula, convolver (IR em WAV), DDC (.vdc),
  EQ gráfico (AutoEQ), Liveprog (scripts EEL2) com console, exportar/importar configurações.
- ViPER: igual à versão original.

## Usar junto com o app JamesDSP (oficial)
Dois apps rootless capturando ao mesmo tempo **não se encadeiam sozinhos** (cada um pega o som original e
toca a sua cópia: som dobrado). Para usar o RootlessJamesDSP oficial junto com o ViPER:
1. Abra o app JamesDSP e ligue-o (ele captura e silencia os apps originais).
2. Neste app: ⓘ Status → "Use with the JamesDSP app" → ligue "Process JamesDSP's output".
3. Ligue o ViPER. Ele passa a processar só a saída do JamesDSP (ordem: JamesDSP → ViPER) e silencia essa saída.
   Se o JamesDSP não estiver tocando, o ViPER trabalha nos apps originais; o Status mostra o estado.
Só funciona se o app JamesDSP permitir que sua saída seja capturada; se não permitir, o Status avisa
("cannot be chained") e o ViPER não consegue ficar depois dele. A ordem ViPER → JamesDSP não é possível
com o app oficial. Não testado em aparelho.

## Limitações (do Android, não do app)
- Apps que proíbem captura (Spotify, Chrome, etc.) não podem ser processados.
- Latência ≈ buffer (padrão 2048 frames ≈ 43 ms, ajustável em Status). Com os dois DSPs ligados o custo de CPU soma.
- A projeção precisa ser reautorizada se o sistema ou você a parar.

## Compilar
AGP 9.4 / Gradle 9.7. Use o workflow `Build rootless APK` (Actions) ou `./gradlew assembleDebug` com NDK 27.
Teste dos motores no PC (ViPER, JamesDSP e a cadeia), sem Android:
`cmake -S app/src/main/cpp -B /tmp/vt -DVIPER_HOST_TEST=ON && cmake --build /tmp/vt && /tmp/vt/viper_host_test`

## Licença
Mistura código GPL-3 (ViPER4Android/ViPERFX_RE e RootlessJamesDSP/libjamesdsp): o resultado é GPL-3.
