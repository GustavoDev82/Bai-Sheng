# Prompt de continuidade — Bai Sheng

Continue este projeto Android existente sem substituir sua identidade nem criar funções fora do escopo. O Bai Sheng é exclusivamente um controlador de resolução de tela.

## Identidade visual
- Interface principal em HTML, CSS e JavaScript dentro de Android WebView.
- Paleta: azul, preto e branco; estética Technical Engineering + Gaming Command Center.
- Linguagem da interface: português brasileiro.
- Navegação: Início, Dispositivos, Resoluções e Ajustes.

## Funções permitidas
- Catálogo de presets de resolução e referências de modelos.
- Editor de largura, altura, DPI opcional e modos FIT/EXACT.
- Aplicar resolução via Shizuku (`wm size`, `wm density`).
- Capturar e restaurar resolução/DPI originais.
- Bolha flutuante opcional: toque curto alterna perfis LOW/HIGH; toque longo abre o aplicativo; notificação abre o aplicativo.
- Controle manual no próprio app, independente da bolha.

## Restrições
Não adicionar monitoramento de FPS, CPU, GPU, RAM, bateria, temperatura, rede, boosters, limpeza de memória ou otimização genérica. Não afirmar que reduzir a resolução aumenta a precisão física do touch. Não inventar resoluções oficiais; mantenha modelos como referências e sinalize os Apple como não aplicáveis ao Android.

Preserve package `com.grx.exclusive`, Android 11+, Shizuku e o nome de saída `Bai-Sheng.apk`. Antes de declarar build bem-sucedido, execute os testes e o build Gradle.
