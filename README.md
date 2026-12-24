# iudi98199-wqq
Uma IA que cria script de Roblox

## Aplicativo Android

O projeto Android está em `IUDI_ROBLOX_AI_2_0/`. Para gerar o APK, abra a aba
**Actions**, execute **Gerar APK Android** e baixe o artefato
**IUDI-ROBLOX-AI-APK** da execução concluída. Para a maioria dos celulares, use
`app-arm64-v8a-debug.apk`; `app-x86_64-debug.apk` é para emuladores x86-64. A
versão 2.1 usa um identificador de pacote próprio para evitar conflito com a
instalação antiga; ela pode aparecer ao lado da versão anterior.

O app pode baixar o modelo Qwen2.5-Coder-0.5B quantizado (~400 MB) em
**Configurações**. O download inicial precisa de internet e espaço livre; depois,
a geração é feita no aparelho. Sem o modelo, também é possível configurar um
servidor HTTPS externo. O APK não contém chave de API.

O backend nativo usa [llama.cpp](https://github.com/ggml-org/llama.cpp), sob
licença MIT. O modelo é uma conversão GGUF do Qwen2.5-Coder-0.5B-Instruct,
licenciado sob Apache-2.0; consulte o aviso de terceiros no app e a página do
modelo antes de redistribuí-lo. As licenças também estão em
`IUDI_ROBLOX_AI_2_0/THIRD_PARTY_NOTICES.txt`.
