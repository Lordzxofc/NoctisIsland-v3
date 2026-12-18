# Noctis Island (V3)

Ilha Dinâmica AMOLED minimalista (preto e branco) com toque traseiro contextual, mídia, notificações com resposta rápida, bolha satélite para dois eventos simultâneos, carregamento com potência estimada, timer integrado e painel de ações rápidas — 100% offline e sem root.

## Como compilar no GitHub Actions
1. Extraia este ZIP em uma pasta no computador (ex.: `NoctisIsland`).
2. Crie um repositório no GitHub e envie todos os arquivos (inclusive a pasta oculta `.github/`).
3. Abra a aba **Actions** no repositório e aguarde (ou acione manualmente **Build Noctis Island APK**).
4. Baixe o artifact `NoctisIsland-v3.0.0-debug` e instale o APK no POCO X5 5G.

## Configuração inicial no POCO X5 5G (HyperOS)
1. Abra o **Noctis Island** e ative:
   - **Acessibilidade** (exibe a ilha sobre a barra de status e executa ações como print/bloqueio).
   - **Acesso a Notificações** (lê mídia em reprodução, alertas e resposta rápida).
   - **Não Perturbe** (opcional, para alternar modo silencioso no painel rápido).
2. Nas configurações do app no HyperOS:
   - Ative **Início automático**.
   - Em **Economia de bateria**, selecione **Sem restrições**.
   - Se desejar, trave o app na tela de aplicativos recentes.
3. Na aba **Visual**, ajuste **Posição Y / Largura / Altura / Raio** usando o botão **Calibrar furo** até encaixar exatamente na câmera frontal.
4. Na aba **Gestos**, teste a sensibilidade do toque traseiro (2x e 3x) usando o botão de teste ao vivo.

## Privacidade
O aplicativo **não solicita permissão de internet**. Todos os dados ficam exclusivamente na memória local do aparelho.
