# Bai Sheng — Resolution Control

Aplicativo Android dedicado exclusivamente à alteração e restauração da resolução lógica do display. Interface em HTML, CSS e JavaScript dentro de WebView; integração com Android/Shizuku em Kotlin.

## Recursos
- Aplicar resoluções predefinidas e dimensões personalizadas.
- Modo FIT: mantém a proporção nativa dentro dos limites solicitados; modo EXACT: envia as dimensões exatas.
- Biblioteca de referências de dispositivos Motorola, Samsung, Xiaomi/POCO, realme, REDMAGIC e Apple (Apple apenas como referência).
- Capturar e restaurar a configuração original de resolução e densidade.
- Bolha flutuante opcional: toque curto alterna LOW/HIGH; toque longo abre o Bai Sheng; a notificação persistente também abre o aplicativo.
- Controle manual integral pelo aplicativo, sem necessidade de ativar a bolha.

## Requisitos
- Android 11 (API 30) ou superior.
- Shizuku instalado e iniciado, com autorização concedida ao Bai Sheng.
- Permissão “Exibir sobre outros apps” somente se a bolha flutuante for ativada.

## Construir APK
O projeto usa Gradle 8.9, Android Gradle Plugin 8.7.3, Kotlin 2.0.21 e JDK 17.

```bash
./gradlew --no-daemon :core:domain:test :feature:bsse:test :core:data:test :feature:overlay:test
./gradlew --no-daemon :app:copyDebugApk
```

APK de saída: `app/build/outputs/apk/debug/Bai-Sheng.apk`.

Também há workflow GitHub Actions em `.github/workflows/android-apk.yml` para gerar o APK e publicar como artefato.

## Uso
1. Instale e inicie Shizuku.
2. Abra Bai Sheng e conceda a autorização Shizuku.
3. Toque em “Salvar configuração original” antes da primeira alteração (o controlador também tenta capturar automaticamente).
4. Escolha um preset ou configure largura/altura no Resolution Studio.
5. Selecione FIT ou EXACT e aplique.
6. Para usar a bolha, habilite-a na tela inicial e conceda a permissão de sobreposição. Para voltar manualmente, toque na notificação do serviço ou abra o aplicativo normalmente.
7. Use “Restaurar original” para retornar ao estado capturado.

## Observações técnicas
- `wm size` altera a resolução lógica do Android. Não altera a taxa de amostragem do digitalizador nem garante melhoria de latência ou precisão do toque.
- FIT calcula dimensões pares dentro da caixa solicitada preservando a proporção física reportada pelo Android. O comportamento interno de jogos e aplicativos ainda depende de cada aplicação.
- EXACT aplica as dimensões literais e pode causar distorção, barras ou recorte conforme o aplicativo.
- A biblioteca de aparelhos é uma coleção de referências de resolução, não uma detecção automática do modelo conectado. Confirme a resolução real do dispositivo antes de aplicar.
- Apple/iPhone é apenas referência visual; esses modos não podem ser aplicados a um Android.
- A bolha flutuante é opcional. Desativá-la não desativa o controle manual dentro do Bai Sheng.

### Perfis da bolha
Abra **Resoluções → Resolution Studio**, informe as dimensões e use **Salvar como LOW** ou **Salvar como HIGH**. A bolha alterna esses dois perfis. Os valores iniciais são 720×1600 (LOW) e 1080×2400 (HIGH), até serem personalizados.
