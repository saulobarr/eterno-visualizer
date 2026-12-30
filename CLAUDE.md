# Eterno Studio — instruções para o Claude Code

Leia antes de trabalhar: `docs/ETERNO_MASTER_v3.md` (Parte 0: papel, regras invioláveis, protocolo), `ETERNO_STATE.md` (estado e histórico), `docs/ROADMAP.md`, `docs/ARCHITECTURE.md`, `docs/DESIGN_SYSTEM.md`.

- Fale com o fundador em português simples; código, commits e nomes técnicos em inglês.
- Um bloco = um tema = um PR. Feche cada bloco com `/bloco-eterno` e entregue o APK de teste com `/apk-teste`.
- Merge só com CI verde e quando o fundador disser "pode mesclar". No máximo 3 ou 4 blocos sem teste no Redmi.
- Prévia = MP4: anime sempre pelo tempo de mídia. Depois de mexer em render/animação, use os subagentes `determinism-reviewer` e `gles-reviewer`.
- Hooks do projeto (`.claude/settings.json`): compilam e ligam os shaders depois de cada edição em arquivo com GLSL; bloqueiam edição do Gradle Wrapper e de chaves de assinatura.
- Build local: `./gradlew --no-daemon -q :app:testDebugUnitTest :app:assembleDebug` (o script do ambiente instala o SDK em `/opt/android-sdk` e escreve `local.properties`).
- Ao entregar o link direto do APK, confirme que o asset `Eterno-Studio-Beta.apk` existe na release `beta` (a release pode ser editada e a subida do arquivo falhar, gerando 404 no link).
