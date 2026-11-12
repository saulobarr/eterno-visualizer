# Eterno Studio 5.4.3 Beta — Etapa de Estética

**Status:** build de desenvolvimento; só considerar aprovada no Redmi após QA manual.

## Objetivo

Criar um começo sólido para a área Estética sem alterar o motor de exportação da 5.3, sem remover o Workspace/backup da 5.4.2 e sem criar novas dependências de renderização.

## O que mudou

- Aba **Estética** (antiga "Cores") dentro do editor; preserva todos os controles de Forma, Dinâmica, FX, Camadas e Projeto.
- Alternância entre **Paletas** (11 estilos existentes), **Cor sólida** (um HEX), **Gradiente** (3 pontos HEX).
- Prévia de cor e validação de entradas opacas `#RRGGBB`; entradas incompletas não alteram projeto.
- Cores resolvidas por `artPalette()` tanto na renderização **OpenGL ES** quanto no **Canvas**, inclusive efeitos, partículas e espectro.
- Serialização compatível com a v3 dos projetos; campos opcionais novos mantêm projetos antigos intactos. Backup portátil v1 carrega os campos novos como parte do JSON do projeto.
- VersionCode **16**, aplicação debug **com.eterno.visualizer.beta**; instalação sobre a 5.4.2 assinada pela mesma chave persistente, preservando projetos.
- Testes unitários de cor, dados antigos, importação e backup.

## Verificação no Redmi (não desinstalar)

1. **Antes de atualizar:** na 5.4.2 exportar backup para um local seguro. Manter kit de assinatura privado.
2. Baixar APK do artefato da compilação **5.4.3** via GitHub Actions e instalar **por cima** da Beta existente; não limpar dados. A versão 5.3 e Alpha devem permanecer independentes.
3. Confirmar se os projetos da Beta 5.4.2 ainda aparecem, abrem e salvam.
4. No editor, selecionar **Estética > Cor sólida**; escrever `#FF8844`, confirmar prévia; exportar vídeo (1080p e 2K/30 fps) e comparar cores.
5. Selecionar **Gradiente**, editar início `#4A2B88`, centro `#16B8DA`, final `#F6C56F`; prévia deve usar as três cores, inclusive nas cenas GPU.
6. Testar entradas inválidas como `#XYZ000`; a cor anterior deve continuar até completar HEX válido.
7. Salvar, fechar app, reabrir projeto: cores e modo persistem.
8. Exportar backup, importar, abrir a cópia e validar as cores. Áudio precisará ser revinculado.
9. Testar troca **Essencial / Avançado**, cenas, kick, 2K e exportação; confirmar desempenho fluido.
10. Se ocorrer erro, **não desinstalar**; trazer print do erro e conservar backup.

## Limites deste incremento

- Ainda não é o redesign completo do editor; o primeiro passo estrutura a identidade visual em um só lugar.
- Não cria novos templates ou shaders; estes serão abordados em incrementos posteriores.
- Não transfere automaticamente dados entre app Alpha, 5.3 e Beta.
