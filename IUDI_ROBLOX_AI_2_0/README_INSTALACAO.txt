IUDI ROBLOX AI 2.0 — PROJETO ANDROID NATIVO

O que foi adicionado:
- Aplicativo Android nativo com WebView para a interface original.
- Botão "Ativar painel flutuante".
- Solicitação oficial da permissão "Exibir sobre outros apps".
- Bolha IUDI arrastável e painel simples por cima de outros apps.
- Geração local opcional com o modelo Qwen Coder depois do primeiro download.
- Campo para configurar o endereço HTTPS do servidor da IA como alternativa.

IMPORTANTE:
- Este ZIP é um PROJETO FONTE Android Studio, não um APK já compilado.
- Abra a pasta no Android Studio e aguarde a sincronização Gradle.
- Gere o APK em Build > Build Bundle(s) / APK(s) > Build APK(s).
- O painel flutuante é um atalho/assistente de abertura; não lê nem controla o Roblox.
- Para usar a IA offline, abra Configurações e baixe o modelo uma vez (~400 MB).
  O primeiro download exige internet e pelo menos 450 MB livres; depois, os prompts
  são processados no aparelho. A qualidade e a velocidade dependem do dispositivo.
- Se preferir, configure um servidor Node.js HTTPS com OPENAI_API_KEY protegida e
  cole o endereço no botão "Servidor IA".
- Não coloque a chave de API dentro do APK.
- Para compilar, use Android Studio recente, JDK 17 e SDK Android 35.
- O build Android também precisa do NDK 27.2.12479018, CMake 3.31.6 e da revisão
  do llama.cpp fixada no workflow do GitHub Actions. O workflow baixa essa
  dependência automaticamente; para compilar localmente, defina
  LLAMA_CPP_SOURCE para um checkout dessa mesma revisão.

IDENTIDADE VISUAL:
- A imagem enviada foi aplicada como ícone do app Android e como marca da interface IUDI.
